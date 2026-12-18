//! The install request the launcher hands the installer library, and the small reply objects it
//! gets back.
//!
//! The launcher writes one JSON object ([`InstallRequest`]), and [`InstallRequest::parse`] checks
//! it before anything touches the player's files. The replies are the objects at the end of this
//! file: progress updates for the launcher's listener, and the final result of an install.

use std::path::{Component, Path, PathBuf};

/// The request format this installer reads. A launcher writes it, and a request with another
/// number is refused instead of half understood.
pub const SCHEMA: u32 = 1;

/// What the launcher asks the installer to prepare: the player's files, the engine data and
/// where the bundle goes.
#[derive(Debug, Clone, PartialEq, serde::Deserialize, serde::Serialize)]
#[serde(rename_all = "camelCase", deny_unknown_fields)]
pub struct InstallRequest {
    /// The format of this request: [`SCHEMA`].
    pub schema: u32,
    /// The root holding `research-lock.json` (unpacked from the engine data).
    pub root: PathBuf,
    /// The player's files in the official layout: `versions/26.3/26.3.jar`, `assets/`.
    pub minecraft_dir: PathBuf,
    /// `engine-data.zip`: the exporters' output and the manifest.
    pub engine_data: PathBuf,
    /// The bundle to write, which the game reads (`--resources`).
    pub output: PathBuf,
    /// Also copy the sounds, panorama, fonts, languages and built-in packs.
    #[serde(default)]
    pub extras: bool,
}

impl InstallRequest {
    /// Parses and checks a request: its schema, that every path is absolute and has no `..`, and
    /// that the output is none of the folders it reads.
    pub fn parse(json: &str) -> Result<Self, String> {
        let request: Self = serde_json::from_str(json)
            .map_err(|error| format!("the install request is invalid: {error}"))?;
        if request.schema != SCHEMA {
            return Err(format!(
                "the install request is schema {}, but this installer reads schema {SCHEMA}",
                request.schema
            ));
        }
        let paths = [
            ("root", &request.root),
            ("Minecraft folder", &request.minecraft_dir),
            ("engine data", &request.engine_data),
            ("output", &request.output),
        ];
        for (what, path) in paths {
            if !path.is_absolute() {
                return Err(format!(
                    "the install request's {what} {} is not absolute",
                    path.display()
                ));
            }
            if path.components().any(|part| part == Component::ParentDir) {
                return Err(format!("the install request's {what} {} has a `..`", path.display()));
            }
        }
        for (what, path) in [
            ("root", &request.root),
            ("Minecraft folder", &request.minecraft_dir),
            ("engine data", &request.engine_data),
        ] {
            if request.output == *path {
                return Err(format!(
                    "the install request's output {} is the same as its {what}",
                    request.output.display()
                ));
            }
        }
        Ok(request)
    }
}

/// `{"ok":true,"fraction":F,"message":"..."}`: one update for the launcher's listener.
// The Android JNI module is the only caller outside the tests, and it is cfg'd out on the host.
#[cfg_attr(not(target_os = "android"), allow(dead_code))]
pub fn progress_json(fraction: f32, message: &str) -> String {
    serde_json::json!({
        "ok": true,
        "fraction": fraction.clamp(0.0, 1.0),
        "message": message,
    })
    .to_string()
}

/// `{"ok":true,"output":"...","files":N,"bytes":N}`: the finished bundle.
#[cfg_attr(not(target_os = "android"), allow(dead_code))]
pub fn done_json(output: &Path, files: u64, bytes: u64) -> String {
    serde_json::json!({
        "ok": true,
        "output": output.to_string_lossy(),
        "files": files,
        "bytes": bytes,
    })
    .to_string()
}

/// `{"ok":false,"error":"..."}`: why the install stopped.
#[cfg_attr(not(target_os = "android"), allow(dead_code))]
pub fn error_json(message: &str) -> String {
    serde_json::json!({
        "ok": false,
        "error": message,
    })
    .to_string()
}

#[cfg(test)]
mod tests {
    use super::*;

    const ROOT: &str = "/data/user/0/dev.horizon/files";

    /// A valid request with the paths the launcher's folders give it.
    fn request() -> String {
        format!(
            r#"{{"schema":1,"root":"{ROOT}/root","minecraftDir":"{ROOT}/minecraft","engineData":"{ROOT}/engine/engine-data.zip","output":"{ROOT}/horizon/26.3"}}"#
        )
    }

    fn reply(json: &str) -> serde_json::Value {
        serde_json::from_str(json).unwrap()
    }

    #[test]
    fn a_valid_request_parses() {
        let request = InstallRequest::parse(&request()).unwrap();
        assert_eq!(request.schema, SCHEMA);
        assert_eq!(request.root, PathBuf::from(format!("{ROOT}/root")));
        assert_eq!(request.minecraft_dir, PathBuf::from(format!("{ROOT}/minecraft")));
        assert_eq!(request.engine_data, PathBuf::from(format!("{ROOT}/engine/engine-data.zip")));
        assert_eq!(request.output, PathBuf::from(format!("{ROOT}/horizon/26.3")));
        assert!(!request.extras);
    }

    #[test]
    fn a_relative_path_is_refused() {
        let json = request().replace(
            &format!(r#""{ROOT}/horizon/26.3""#),
            r#""horizon/26.3""#,
        );
        let error = InstallRequest::parse(&json).unwrap_err();
        assert!(error.contains("not absolute"), "{error}");
    }

    #[test]
    fn a_parent_component_is_refused() {
        let json = request().replace(
            &format!(r#""{ROOT}/horizon/26.3""#),
            &format!(r#""{ROOT}/horizon/../26.3""#),
        );
        let error = InstallRequest::parse(&json).unwrap_err();
        assert!(error.contains(".."), "{error}");
    }

    #[test]
    fn a_wrong_schema_is_refused() {
        let json = request().replace(r#""schema":1"#, r#""schema":2"#);
        let error = InstallRequest::parse(&json).unwrap_err();
        assert!(error.contains("schema 2"), "{error}");
        assert!(error.contains("schema 1"), "{error}");
    }

    #[test]
    fn an_unknown_key_is_refused() {
        let json = request().replace(r#""schema":1"#, r#""schema":1,"surprise":true"#);
        let error = InstallRequest::parse(&json).unwrap_err();
        assert!(error.contains("surprise"), "{error}");
    }

    #[test]
    fn an_output_that_is_an_input_folder_is_refused() {
        let json = request().replace(
            &format!(r#""output":"{ROOT}/horizon/26.3""#),
            &format!(r#""output":"{ROOT}/minecraft""#),
        );
        let error = InstallRequest::parse(&json).unwrap_err();
        assert!(
            error.contains("is the same as its Minecraft folder"),
            "{error}"
        );
    }

    #[test]
    fn progress_replies_carry_the_fraction_and_the_message() {
        let reply = reply(&progress_json(0.25, "Copying the assets"));
        assert!(reply["ok"].as_bool().unwrap());
        assert_eq!(reply["fraction"], 0.25);
        assert_eq!(reply["message"], "Copying the assets");
    }

    #[test]
    fn done_replies_carry_the_bundle_its_files_and_bytes() {
        let reply = reply(&done_json(Path::new(&format!("{ROOT}/horizon/26.3")), 42, 1234));
        assert!(reply["ok"].as_bool().unwrap());
        assert_eq!(reply["output"].as_str().unwrap(), format!("{ROOT}/horizon/26.3"));
        assert_eq!(reply["files"], 42u64);
        assert_eq!(reply["bytes"], 1234u64);
    }

    #[test]
    fn error_replies_carry_the_message() {
        let reply = reply(&error_json("Missing 26.3.jar"));
        assert!(!reply["ok"].as_bool().unwrap());
        assert_eq!(reply["error"], "Missing 26.3.jar");
    }
}
