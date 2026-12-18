//! `horizon-prepare install`: assembles the prepared resources bundle on a device without Java,
//! for the Android installer library. The engine data baked into the app holds the exporters'
//! output and the manifest; the player's own downloaded (or imported) client files give the
//! assets, the data and the world generator's bundle.

use crate::artifacts::{self, Inputs, Lock};
use crate::pyjson::Value;
use crate::{check, digest, open_zip, pool, sounds, Log, Progress, CANCELLED, SCHEMA};
use std::fs;
use std::path::{Path, PathBuf};
use std::sync::atomic::{AtomicBool, Ordering};

/// What the Android installer assembles: the player's own downloaded (or imported)
/// Minecraft files plus the engine data baked at build time.
pub struct InstallOptions {
    /// The root holding research-lock.json (unpacked from engine data).
    pub root: PathBuf,
    /// The player's files in the official layout: versions/26.3/26.3.jar,
    /// assets/indexes/34.json and assets/objects/ (the version JSON, when there, names the index).
    pub minecraft_dir: PathBuf,
    /// engine-data.zip: the exporters' output and the manifest.
    pub engine_data: PathBuf,
    /// The bundle the game reads (`--resources`).
    pub output: PathBuf,
    /// Also copy the sounds, panorama, fonts, languages and built-in packs.
    pub extras: bool,
}

/// Assembles the bundle from the player's files and `engine_data`, atomically (an
/// `output.partial` folder promoted at the end), and returns the output path. `cancel`
/// is checked between files.
pub fn install(
    options: &InstallOptions,
    log: Log<'_>,
    progress: Progress<'_>,
    cancel: &AtomicBool,
) -> Result<PathBuf, String> {
    let root = std::path::absolute(&options.root)
        .map_err(|e| format!("{}: {e}", options.root.display()))?;
    let output = std::path::absolute(&options.output)
        .map_err(|e| format!("{}: {e}", options.output.display()))?;
    let lock = Lock::read(&root)?;
    let staging = staging_dir(&output);
    if staging.exists() {
        fs::remove_dir_all(&staging).map_err(|e| format!("{}: {e}", staging.display()))?;
    }
    crate::mkdir(&staging)?;
    let assembled = assemble(options, &lock, &root, &staging, log, progress, cancel);
    if let Err(error) = assembled {
        let _ = fs::remove_dir_all(&staging);
        return Err(error);
    }
    promote(&staging, &output)?;
    progress(1.0);
    log(&format!("Installed Horizon resources: {}", output.display()));
    Ok(output)
}

/// Unpacks the engine data, checks the player's files, copies the client's assets and data,
/// the extras, and checks the manifest, into `staging`.
fn assemble(
    options: &InstallOptions,
    lock: &Lock,
    root: &Path,
    staging: &Path,
    log: Log,
    progress: Progress,
    cancel: &AtomicBool,
) -> Result<(), String> {
    check_cancel(cancel)?;
    log("Unpacking the engine data");
    unpack_engine(&options.engine_data, staging, cancel)?;
    progress(0.2);
    check_cancel(cancel)?;
    log("Checking the game files");
    let client = verify_game_files(lock, Some(&options.minecraft_dir), log, cancel)?;
    progress(0.4);
    check_cancel(cancel)?;
    log("Copying the client's assets and data");
    crate::extract_client_resources(&client, staging, None, Some(cancel))?;
    crate::worldgen_bundles(&client, &client, staging, log)?;
    progress(0.65);
    if options.extras {
        log("Copying the extras");
        for kind in ["sounds", "panorama", "fonts", "languages", "packs"] {
            check_cancel(cancel)?;
            sounds::add_assets(
                kind,
                root,
                Some(staging),
                Some(&options.minecraft_dir),
                &Inputs::default(),
                log,
            )?;
        }
    }
    progress(0.85);
    check_cancel(cancel)?;
    log("Checking the manifest");
    verify_manifest(staging, lock, &client)?;
    check::write_stamp(staging)?;
    progress(0.95);
    check_cancel(cancel)?;
    Ok(())
}

fn check_cancel(cancel: &AtomicBool) -> Result<(), String> {
    if cancel.load(Ordering::Relaxed) {
        return Err(CANCELLED.into());
    }
    Ok(())
}

/// `output.partial`: the folder assembled beside the bundle and promoted when complete.
fn staging_dir(output: &Path) -> PathBuf {
    let name = output
        .file_name()
        .map(|name| name.to_string_lossy().into_owned())
        .unwrap_or_else(|| "resources".into());
    output.with_file_name(format!("{name}.partial"))
}

/// Replaces `output` with `staging`: an earlier bundle moves aside first, so a failure puts it
/// back instead of leaving half a bundle.
fn promote(staging: &Path, output: &Path) -> Result<(), String> {
    crate::mkdir(output.parent().unwrap_or_else(|| Path::new(".")))?;
    if !output.exists() {
        return fs::rename(staging, output).map_err(|e| format!("{}: {e}", output.display()));
    }
    let old = output.with_file_name(format!(
        "{}.old",
        output
            .file_name()
            .map(|name| name.to_string_lossy().into_owned())
            .unwrap_or_else(|| "resources".into())
    ));
    if old.exists() {
        fs::remove_dir_all(&old).map_err(|e| format!("{}: {e}", old.display()))?;
    }
    fs::rename(output, &old).map_err(|e| format!("{}: {e}", output.display()))?;
    match fs::rename(staging, output) {
        Ok(()) => {
            let _ = fs::remove_dir_all(&old);
            Ok(())
        }
        Err(e) => {
            let _ = fs::rename(&old, output);
            Err(format!("{}: {e}", output.display()))
        }
    }
}

/// Writes every member of `engine_data` under `destination`, refusing absolute or `..` paths.
fn unpack_engine(
    engine_data: &Path,
    destination: &Path,
    cancel: &AtomicBool,
) -> Result<(), String> {
    let mut archive = open_zip(engine_data)?;
    for name in crate::zip_names(&archive)? {
        check_cancel(cancel)?;
        if name.ends_with('/') {
            continue;
        }
        let relative = crate::member_path(&name, &format!("Invalid engine data path: {name}"))?;
        let data = crate::zip_bytes(&mut archive, &name)?;
        crate::write_if_changed(&destination.join(relative), &data)?;
    }
    Ok(())
}

/// Checks the player's files: the client jar against the lock's pinned SHA-1, and every asset
/// object the index lists against its own. Returns the client jar.
fn verify_game_files(
    lock: &Lock,
    minecraft: Option<&Path>,
    log: Log,
    cancel: &AtomicBool,
) -> Result<PathBuf, String> {
    let files = artifacts::game_files(minecraft, &lock.version);
    let client = files.client.clone();
    if !client.is_file() {
        return Err(format!(
            "Missing {}. {}",
            client.display(),
            files.hint(&lock.version)
        ));
    }
    let pinned = lock.pin("client_sha1")?;
    let actual = digest(&client, "sha1")?;
    if actual != pinned {
        return Err(format!(
            "{} is not the pinned {} client jar: expected sha1 {pinned}, got {actual}. Download it again.",
            client.display(),
            lock.version
        ));
    }
    let manifest = if files.manifest.is_file() {
        crate::read_json(&files.manifest).ok()
    } else {
        None
    };
    let index = asset_index(lock, &files, manifest.as_ref())?;
    let bytes = crate::read(&index)?;
    let sha1 = crate::hex(&<sha1::Sha1 as sha1::Digest>::digest(&bytes));
    let expected = manifest
        .as_ref()
        .and_then(|manifest| manifest.get("assetIndex"))
        .and_then(|info| info.get("sha1"))
        .and_then(Value::as_str);
    if expected != Some(sha1.as_str()) && !lock.asset_index_accepted(&sha1) {
        log(&format!(
            "{} is an asset index Horizon does not know yet (sha1 {sha1}); Mojang may have \
             republished it. Using it: every file is still checked against its own SHA-1.",
            index.display()
        ));
    }
    let text = String::from_utf8(bytes).map_err(|e| format!("{}: {e}", index.display()))?;
    let document =
        crate::pyjson::loads(&text).map_err(|e| format!("{}: {e}", index.display()))?;
    let objects = document
        .get("objects")
        .and_then(Value::as_object)
        .ok_or_else(|| format!("{} has no objects", index.display()))?;
    pool::map(objects, |(name, info)| {
        check_cancel(cancel)?;
        let hash = info
            .get("hash")
            .and_then(Value::as_str)
            .ok_or_else(|| format!("{name} has no hash in the asset index"))?;
        let path = sounds::object_path(&files.assets, hash)?;
        if !path.is_file() {
            return Err(format!(
                "Missing asset object {} (for {name}). Download it again.",
                path.display()
            ));
        }
        if let Some(size) = info
            .get("size")
            .and_then(Value::as_i64)
            .and_then(|size| u64::try_from(size).ok())
        {
            let actual = fs::metadata(&path)
                .map_err(|e| format!("{}: {e}", path.display()))?
                .len();
            if actual != size {
                return Err(format!(
                    "{} is {actual} bytes, the asset index says {size}",
                    path.display()
                ));
            }
        }
        let actual = digest(&path, "sha1")?;
        if actual != hash {
            return Err(format!(
                "{} is not the pinned asset: expected sha1 {hash}, got {actual}",
                path.display()
            ));
        }
        Ok(())
    })?;
    Ok(client)
}

/// The asset index under the player's assets folder: the one the version JSON names, else the
/// only one, else the only one the lock knows.
fn asset_index(
    lock: &Lock,
    files: &artifacts::GameFiles,
    manifest: Option<&Value>,
) -> Result<PathBuf, String> {
    let directory = files.assets.join("indexes");
    if let Some(id) = manifest
        .and_then(|manifest| manifest.get("assetIndex"))
        .and_then(|info| info.get("id"))
        .and_then(Value::as_str)
    {
        if artifacts::safe_relative(id).is_none_or(|path| path.components().count() != 1) {
            return Err(format!("Unsafe asset index id {id:?}"));
        }
        let path = directory.join(format!("{id}.json"));
        if !path.is_file() {
            return Err(format!(
                "Missing {}. Play {} once in your launcher, or download it again.",
                path.display(),
                lock.version
            ));
        }
        return Ok(path);
    }
    let mut indexes: Vec<PathBuf> = fs::read_dir(&directory)
        .map_err(|e| format!("{}: {e}", directory.display()))?
        .filter_map(Result::ok)
        .map(|entry| entry.path())
        .filter(|path| path.extension().is_some_and(|extension| extension == "json"))
        .collect();
    indexes.sort();
    if indexes.len() == 1 {
        return Ok(indexes.remove(0));
    }
    let mut known = indexes
        .iter()
        .filter(|path| digest(path, "sha1").is_ok_and(|sha1| lock.asset_index_accepted(&sha1)));
    match (known.next(), known.next()) {
        (Some(only), None) => Ok(only.clone()),
        _ => Err(format!(
            "{} holds {} asset indexes and the version JSON is missing: pass the official launcher folder",
            directory.display(),
            indexes.len()
        )),
    }
}

/// The client jar's `version.json`, when the jar can be read without the JVM.
fn client_version(client: &Path) -> Option<Value> {
    let mut archive = open_zip(client).ok()?;
    let text = crate::zip_text(&mut archive, "version.json").ok()?;
    crate::pyjson::loads(&text).ok()
}

/// The files the manifest records a SHA-256 for, which the engine data must hold: the exporter
/// outputs, by name.
fn manifest_files(manifest: &Value) -> Vec<(String, String)> {
    let mut files = Vec::new();
    for (name, key) in [
        ("facts.json", "facts_sha256"),
        ("block-tags.json", "block_tags_sha256"),
        ("model-states.json", "model_states_sha256"),
        ("cached-collision.nbt", "collision_sha256"),
    ] {
        if let Some(hash) = manifest.get(key).and_then(Value::as_str) {
            files.push((name.to_string(), hash.to_string()));
        }
    }
    for key in ["health_files_sha256", "motion_files_sha256", "render_files_sha256"] {
        if let Some(entries) = manifest.get(key).and_then(Value::as_object) {
            for (name, hash) in entries {
                if let Some(hash) = hash.as_str() {
                    files.push((name.clone(), hash.to_string()));
                }
            }
        }
    }
    files
}

/// The manifest engine data brings: this preparer's schema and pinned version, the client jar's
/// data version when `version.json` is readable, and the hashes of the files it names.
fn verify_manifest(resources: &Path, lock: &Lock, client: &Path) -> Result<(), String> {
    let path = resources.join("horizon-resources.json");
    let manifest =
        crate::read_json(&path).map_err(|e| format!("{e}: the engine data has no manifest"))?;
    let schema = manifest.get("schema").and_then(Value::as_i64);
    if schema != Some(SCHEMA) {
        return Err(format!(
            "{} has schema {}, this preparer writes {SCHEMA}: rebuild the engine data",
            path.display(),
            schema.map_or("none".into(), |schema| schema.to_string())
        ));
    }
    let minecraft = manifest.get("minecraft").and_then(Value::as_str);
    if minecraft != Some(lock.version.as_str()) {
        return Err(format!(
            "{} is prepared for Minecraft {}, this preparer pins {}: rebuild the engine data",
            path.display(),
            minecraft.unwrap_or("unknown"),
            lock.version
        ));
    }
    if let Some(world) = client_version(client)
        .and_then(|version| version.get("world_version").and_then(Value::as_i64))
    {
        let recorded = manifest.get("data_version").and_then(Value::as_i64);
        if recorded != Some(world) {
            return Err(format!(
                "{} has data_version {}, the client jar's version.json has {world}: rebuild the engine data",
                path.display(),
                recorded.map_or("none".into(), |version| version.to_string())
            ));
        }
    }
    for (name, expected) in manifest_files(&manifest) {
        let file = resources.join(&name);
        if !file.is_file() {
            return Err(format!("The engine data has no {name}"));
        }
        let actual = digest(&file, "sha256")?;
        if actual != expected {
            return Err(format!(
                "{name} in the engine data is not the manifest's: expected sha256 {expected}, got {actual}"
            ));
        }
    }
    Ok(())
}

#[cfg(test)]
mod tests {
    use super::*;
    use std::io::Write;

    fn zip(path: &Path, members: &[(&str, &[u8])]) {
        fs::create_dir_all(path.parent().unwrap()).unwrap();
        let mut archive = zip::ZipWriter::new(fs::File::create(path).unwrap());
        for (name, data) in members {
            archive
                .start_file(*name, zip::write::SimpleFileOptions::default())
                .unwrap();
            archive.write_all(data).unwrap();
        }
        archive.finish().unwrap();
    }

    fn sha1(data: &[u8]) -> String {
        use sha1::Digest;
        crate::hex(&sha1::Sha1::digest(data))
    }

    const ASSET: &[u8] = b"asset";
    const OBJECT: &[u8] = b"object";

    /// A player's folder with the official layout and an engine-data.zip, all tiny.
    struct Fixture {
        dir: PathBuf,
        root: PathBuf,
        minecraft: PathBuf,
        engine: PathBuf,
        output: PathBuf,
        object: PathBuf,
        engine_members: Vec<(String, Vec<u8>)>,
    }

    impl Fixture {
        fn new(name: &str) -> Self {
            let dir = std::env::temp_dir().join(format!(
                "horizon-install-{name}-{}",
                std::process::id()
            ));
            let _ = fs::remove_dir_all(&dir);
            let root = dir.join("root");
            fs::create_dir_all(&root).unwrap();
            let minecraft = dir.join("minecraft");
            let engine = dir.join("engine-data.zip");
            let output = dir.join("out/26.3");
            // The client jar: its version, one asset, one data file, and one file per world
            // generator bundle (the copy compares the two sides).
            let mut members: Vec<(String, Vec<u8>)> = vec![
                ("version.json".into(), br#"{"world_version": 42}"#.to_vec()),
                ("assets/minecraft/test.txt".into(), ASSET.to_vec()),
                ("data/minecraft/test.json".into(), b"data".to_vec()),
            ];
            for (_, path) in crate::WORLDGEN_BUNDLES {
                members.push((format!("data/minecraft/{path}/test.json"), b"{}".to_vec()));
            }
            let members: Vec<(&str, &[u8])> = members
                .iter()
                .map(|(name, data)| (name.as_str(), data.as_slice()))
                .collect();
            let client = minecraft.join("versions/9.9/9.9.jar");
            zip(&client, &members);
            let client_sha1 = crate::digest(&client, "sha1").unwrap();
            // One asset object, listed by the index the version JSON names.
            let hash = sha1(OBJECT);
            let object = minecraft
                .join("assets/objects")
                .join(&hash[..2])
                .join(&hash);
            fs::create_dir_all(object.parent().unwrap()).unwrap();
            fs::write(&object, OBJECT).unwrap();
            let index = format!(
                r#"{{"objects": {{"minecraft/test.txt": {{"hash": "{hash}", "size": {}}}}}}}"#,
                OBJECT.len()
            );
            let index_path = minecraft.join("assets/indexes/34.json");
            fs::create_dir_all(index_path.parent().unwrap()).unwrap();
            fs::write(&index_path, &index).unwrap();
            fs::write(
                minecraft.join("versions/9.9/9.9.json"),
                format!(
                    r#"{{"id": "9.9", "assetIndex": {{"id": "34", "sha1": "{}"}}}}"#,
                    sha1(index.as_bytes())
                ),
            )
            .unwrap();
            fs::write(
                root.join("research-lock.json"),
                format!(
                    r#"{{"minecraft": {{"version": "9.9", "java_major": 25, "client_sha1": "{client_sha1}"}}}}"#
                ),
            )
            .unwrap();
            let facts = b"facts";
            let manifest = format!(
                r#"{{"schema": {}, "minecraft": "9.9", "data_version": 42, "facts_sha256": "{}"}}"#,
                crate::SCHEMA,
                crate::sha256_hex(facts)
            );
            let engine_members = vec![
                ("horizon-resources.json".to_string(), manifest.into_bytes()),
                ("facts.json".to_string(), facts.to_vec()),
                ("creative-inventory.json".to_string(), b"{}".to_vec()),
            ];
            let fixture = Fixture {
                dir,
                root,
                minecraft,
                engine,
                output,
                object,
                engine_members,
            };
            fixture.write_engine(None);
            fixture
        }

        /// Writes the engine-data.zip, leaving out the member named `omit`.
        fn write_engine(&self, omit: Option<&str>) {
            let members: Vec<(&str, &[u8])> = self
                .engine_members
                .iter()
                .filter(|(name, _)| Some(name.as_str()) != omit)
                .map(|(name, data)| (name.as_str(), data.as_slice()))
                .collect();
            zip(&self.engine, &members);
        }

        fn options(&self) -> InstallOptions {
            InstallOptions {
                root: self.root.clone(),
                minecraft_dir: self.minecraft.clone(),
                engine_data: self.engine.clone(),
                output: self.output.clone(),
                extras: false,
            }
        }

        fn install(&self, cancel: &AtomicBool) -> Result<PathBuf, String> {
            install(&self.options(), &|_| {}, &|_| {}, cancel)
        }
    }

    #[test]
    fn the_bundle_has_the_client_files_and_the_engine_data() {
        let fixture = Fixture::new("bundle");
        let output = fixture.install(&AtomicBool::new(false)).unwrap();
        assert_eq!(output, fixture.output);
        assert_eq!(
            fs::read(output.join("assets/minecraft/test.txt")).unwrap(),
            ASSET
        );
        assert_eq!(
            fs::read(output.join("data/minecraft/test.json")).unwrap(),
            b"data"
        );
        assert_eq!(fs::read(output.join("facts.json")).unwrap(), b"facts");
        assert!(output.join("creative-inventory.json").is_file());
        assert!(output.join("worldgen/noises.json").is_file());
        assert!(output.join("horizon-resources.json").is_file());
        assert!(output.join(check::STAMP).is_file());
        // The partial folder is promoted, not left behind.
        assert!(!staging_dir(&fixture.output).exists());
        fs::remove_dir_all(&fixture.dir).unwrap();
    }

    #[test]
    fn an_object_that_is_not_the_one_the_index_lists_is_refused() {
        let fixture = Fixture::new("object");
        // The same size, other bytes: only the SHA-1 tells.
        fs::write(&fixture.object, b"OBJECT").unwrap();
        let error = fixture.install(&AtomicBool::new(false)).unwrap_err();
        assert!(error.contains("not the pinned asset"), "{error}");
        assert!(!fixture.output.exists());
        fs::remove_dir_all(&fixture.dir).unwrap();
    }

    #[test]
    fn engine_data_without_a_file_the_manifest_lists_is_refused() {
        let fixture = Fixture::new("missing");
        fixture.write_engine(Some("facts.json"));
        let error = fixture.install(&AtomicBool::new(false)).unwrap_err();
        assert_eq!(error, "The engine data has no facts.json");
        assert!(!fixture.output.exists());
        fs::remove_dir_all(&fixture.dir).unwrap();
    }

    #[test]
    fn cancelling_promotes_nothing() {
        let fixture = Fixture::new("cancel");
        let error = fixture.install(&AtomicBool::new(true)).unwrap_err();
        assert_eq!(error, CANCELLED);
        assert!(!fixture.output.exists());
        assert!(!staging_dir(&fixture.output).exists());
        fs::remove_dir_all(&fixture.dir).unwrap();
    }
}
