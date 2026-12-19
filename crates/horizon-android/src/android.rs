//! Android's entry point, the NativeActivity glue's `android_main`.

use std::path::{Path, PathBuf};

use winit::platform::android::activity::AndroidApp;

use crate::LaunchRequest;

/// Android's entry point, called by the `android-activity` NativeActivity glue.
///
/// There is no command line here: the launcher's launch request in the app's
/// private folder (`launch/launch-request.json`) gives the game's arguments, and
/// without one the app's private folder is the game's home and the prepared 26.3
/// resources live under it.
// The glue declares it with the Rust ABI (`extern "Rust" { fn android_main(app: AndroidApp); }`).
#[unsafe(no_mangle)]
pub fn android_main(app: AndroidApp) {
    android_logger::init_once(
        android_logger::Config::default()
            .with_max_level(log::LevelFilter::Info)
            .with_tag("Horizon"),
    );
    let data = app
        .internal_data_path()
        .unwrap_or_else(|| PathBuf::from("/data/local/tmp/horizon"));
    let request_path = data.join("launch").join("launch-request.json");
    let external_files_dir = app.external_data_path();
    // The request may name the player's Horizon folder on shared storage
    // (`/storage/emulated/0/Horizon`), which "All files access" makes writable.
    let shared_storage = crate::storage::shared_storage_root(external_files_dir.as_deref());
    let mut roots: Vec<&Path> = vec![data.as_path()];
    if let Some(external) = &external_files_dir {
        roots.push(external.as_path());
    }
    if let Some(shared) = &shared_storage {
        roots.push(shared.as_path());
    }
    let args = match LaunchRequest::read(&request_path) {
        Ok(request) => match request.validate(&roots) {
            Ok(()) => {
                let _ = std::fs::remove_file(&request_path);
                request.arguments()
            }
            Err(error) => {
                log::info!("starting with the default folders: {error}");
                default_arguments(&data)
            }
        },
        Err(error) => {
            log::info!("starting with the default folders: {error}");
            default_arguments(&data)
        }
    };
    horizon_client::entry::set_android_app(app);
    horizon_game::run_main(|| horizon_game::main_with(args));
    // The engine starts once per process (its hooks are sealed and the code runtime is
    // set), so this process cannot resume, though Android may call `android_main` again
    // when the activity comes back: end it here and let a resume start a fresh one.
    std::process::exit(0);
}

/// The folders used when there is no launch request: the app's private folder is
/// both the game folder and the home, and the prepared 26.3 resources live under it.
fn default_arguments(data: &Path) -> Vec<std::ffi::OsString> {
    let resources = data.join(".local/horizon-client/26.3");
    [
        ("--game-dir", data.to_path_buf()),
        ("--home", data.to_path_buf()),
        ("--resources", resources),
    ]
    .into_iter()
    .flat_map(|(flag, value)| [std::ffi::OsString::from(flag), value.into_os_string()])
    .collect()
}
