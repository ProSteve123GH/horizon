//! The launch request: what the launcher asks the game to start.
//!
//! Android gives the game process no command line, so the launcher writes one
//! JSON file instead: [`LaunchRequest::read`] reads it, [`LaunchRequest::validate`]
//! checks the folders it names, and [`LaunchRequest::arguments`] turns it into the
//! same `--flag value` arguments every other platform gets on the command line.

use std::ffi::OsString;
use std::path::{Component, Path, PathBuf};

/// The request format this game reads. A launcher writes it, and a request with
/// another number is refused instead of half understood.
pub const SCHEMA: u32 = 1;

/// What the launcher asks the game to start: written as one JSON file by the
/// launcher, read and deleted by `android_main`.
#[derive(Debug, Clone, PartialEq, serde::Serialize, serde::Deserialize)]
#[serde(rename_all = "camelCase", deny_unknown_fields)]
pub struct LaunchRequest {
    /// The format of this file: [`SCHEMA`].
    schema: u32,
    /// The prepared resources (`horizon-prepare`'s output).
    resources: PathBuf,
    /// The game folder: `saves/`, `options.txt`, packs, mods.
    game_dir: PathBuf,
    /// Logs and crash reports.
    home: PathBuf,
    /// A world of `saves/` to open at start.
    world: Option<String>,
    /// A server to join at start.
    server: Option<String>,
    /// The player's name.
    name: Option<String>,
    /// The signed-in account's session JSON.
    session_file: Option<PathBuf>,
    /// Further command-line arguments, passed verbatim.
    extra_args: Vec<String>,
}

impl LaunchRequest {
    /// Reads the request at `path`.
    ///
    /// # Errors
    /// The file cannot be read, is not this request's JSON, or has a [`schema`](SCHEMA)
    /// this game does not read.
    pub fn read(path: &Path) -> Result<Self, String> {
        let json = std::fs::read_to_string(path).map_err(|error| {
            format!("cannot read the launch request {}: {error}", path.display())
        })?;
        let request = serde_json::from_str::<Self>(&json).map_err(|error| {
            format!("the launch request {} is invalid: {error}", path.display())
        })?;
        if request.schema != SCHEMA {
            return Err(format!(
                "the launch request {} is schema {}, but this game reads schema {SCHEMA}",
                path.display(),
                request.schema
            ));
        }
        Ok(request)
    }

    /// Checks that every folder and file named is one the app may use: absolute,
    /// without `..`, and under one of `roots` (the app's own folders). Also checks
    /// the world name, the server address and the extra arguments.
    ///
    /// # Errors
    /// The first value that breaks one of those rules, named in the error.
    pub fn validate(&self, roots: &[&Path]) -> Result<(), String> {
        check_path("resources", &self.resources, roots)?;
        check_path("game folder", &self.game_dir, roots)?;
        check_path("home", &self.home, roots)?;
        if let Some(session_file) = &self.session_file {
            check_path("session file", session_file, roots)?;
        }
        if let Some(world) = &self.world {
            if world.is_empty() || world.contains(['/', '\\']) || world.contains("..") {
                return Err(format!(
                    "the launch request's world {world:?} is not one world folder name"
                ));
            }
        }
        if let Some(server) = &self.server {
            if server.is_empty() || server.chars().any(char::is_whitespace) {
                return Err(format!(
                    "the launch request's server {server:?} is empty or has whitespace"
                ));
            }
        }
        for arg in &self.extra_args {
            if arg.contains('\0') {
                return Err(format!(
                    "the launch request's extra argument {arg:?} has a NUL"
                ));
            }
        }
        Ok(())
    }

    /// The game's command line for this request, in the order the game reads it.
    pub fn arguments(&self) -> Vec<OsString> {
        let mut args = vec![
            OsString::from("--game-dir"),
            self.game_dir.clone().into_os_string(),
            OsString::from("--home"),
            self.home.clone().into_os_string(),
            OsString::from("--resources"),
            self.resources.clone().into_os_string(),
        ];
        if let Some(name) = &self.name {
            args.push(OsString::from("--name"));
            args.push(name.into());
        }
        if let Some(session_file) = &self.session_file {
            args.push(OsString::from("--session-file"));
            args.push(session_file.clone().into_os_string());
        }
        if let Some(world) = &self.world {
            args.push(OsString::from("--quickPlaySingleplayer"));
            args.push(world.into());
        }
        if let Some(server) = &self.server {
            args.push(OsString::from("--server"));
            args.push(server.into());
        }
        args.extend(self.extra_args.iter().map(OsString::from));
        args
    }
}

/// Checks one path of the request: absolute, no `..`, under one of `roots`.
fn check_path(what: &str, path: &Path, roots: &[&Path]) -> Result<(), String> {
    if !path.is_absolute() {
        return Err(format!(
            "the launch request's {what} {} is not absolute",
            path.display()
        ));
    }
    if path.components().any(|part| part == Component::ParentDir) {
        return Err(format!(
            "the launch request's {what} {} has a `..`",
            path.display()
        ));
    }
    if !roots.iter().any(|root| path.starts_with(root)) {
        return Err(format!(
            "the launch request's {what} {} is outside the app's folders",
            path.display()
        ));
    }
    Ok(())
}

#[cfg(test)]
mod tests {
    use super::*;

    const ROOT: &str = "/data/user/0/dev.horizon/files";
    const EXTERNAL: &str = "/storage/emulated/0/Android/data/dev.horizon/files";

    fn request() -> LaunchRequest {
        LaunchRequest {
            schema: SCHEMA,
            resources: PathBuf::from(format!("{ROOT}/.local/horizon-client/26.3")),
            game_dir: PathBuf::from(format!("{ROOT}/game")),
            home: PathBuf::from(format!("{EXTERNAL}/home")),
            world: Some("Survival".to_owned()),
            server: Some("play.example.com:25565".to_owned()),
            name: Some("Steve".to_owned()),
            session_file: Some(PathBuf::from(format!("{ROOT}/session.json"))),
            extra_args: vec!["--fullscreen".to_owned()],
        }
    }

    fn roots() -> [&'static Path; 2] {
        [Path::new(ROOT), Path::new(EXTERNAL)]
    }

    fn strings(args: Vec<OsString>) -> Vec<String> {
        args.into_iter()
            .map(|arg| arg.into_string().unwrap())
            .collect()
    }

    /// Writes `json` to a file of this process's own, reads it as a request, then deletes it.
    fn read_json(name: &str, json: &str) -> Result<LaunchRequest, String> {
        let path =
            std::env::temp_dir().join(format!("horizon-android-{}-{name}.json", std::process::id()));
        std::fs::write(&path, json).unwrap();
        let result = LaunchRequest::read(&path);
        std::fs::remove_file(&path).unwrap();
        result
    }

    #[test]
    fn a_valid_request_is_its_arguments_in_order() {
        let json = format!(
            r#"{{
                "schema": 1,
                "resources": "{ROOT}/.local/horizon-client/26.3",
                "gameDir": "{ROOT}/game",
                "home": "{EXTERNAL}/home",
                "world": "Survival",
                "server": "play.example.com:25565",
                "name": "Steve",
                "sessionFile": "{ROOT}/session.json",
                "extraArgs": ["--fullscreen"]
            }}"#
        );
        let request = read_json("valid", &json).unwrap();
        request.validate(&roots()).unwrap();
        assert_eq!(
            strings(request.arguments()),
            [
                "--game-dir",
                "/data/user/0/dev.horizon/files/game",
                "--home",
                "/storage/emulated/0/Android/data/dev.horizon/files/home",
                "--resources",
                "/data/user/0/dev.horizon/files/.local/horizon-client/26.3",
                "--name",
                "Steve",
                "--session-file",
                "/data/user/0/dev.horizon/files/session.json",
                "--quickPlaySingleplayer",
                "Survival",
                "--server",
                "play.example.com:25565",
                "--fullscreen",
            ]
            .map(str::to_owned)
        );
    }

    #[test]
    fn a_relative_path_is_refused() {
        let mut request = request();
        request.game_dir = PathBuf::from("game");
        let error = request.validate(&roots()).unwrap_err();
        assert!(error.contains("not absolute"), "{error}");
    }

    #[test]
    fn a_parent_component_is_refused() {
        let mut request = request();
        request.home = PathBuf::from(format!("{ROOT}/../elsewhere"));
        let error = request.validate(&roots()).unwrap_err();
        assert!(error.contains(".."), "{error}");
    }

    #[test]
    fn a_path_outside_the_roots_is_refused() {
        let mut request = request();
        request.resources = PathBuf::from("/data/user/0/other.app/files/resources");
        let error = request.validate(&roots()).unwrap_err();
        assert!(error.contains("outside"), "{error}");
    }

    #[test]
    fn a_world_with_a_separator_is_refused() {
        let mut request = request();
        request.world = Some("Survival/nether".to_owned());
        let error = request.validate(&roots()).unwrap_err();
        assert!(error.contains("world"), "{error}");
    }

    #[test]
    fn a_wrong_schema_is_refused() {
        let json = format!(
            r#"{{"schema": 2, "resources": "{ROOT}/r", "gameDir": "{ROOT}/g", "home": "{ROOT}/h", "extraArgs": []}}"#
        );
        let error = read_json("schema", &json).unwrap_err();
        assert!(error.contains("schema 2"), "{error}");
        assert!(error.contains("schema 1"), "{error}");
    }

    #[test]
    fn an_unknown_key_is_refused() {
        let json = format!(
            r#"{{"schema": 1, "resources": "{ROOT}/r", "gameDir": "{ROOT}/g", "home": "{ROOT}/h", "extraArgs": [], "surprise": true}}"#
        );
        let error = read_json("unknown", &json).unwrap_err();
        assert!(error.contains("surprise"), "{error}");
    }
}
