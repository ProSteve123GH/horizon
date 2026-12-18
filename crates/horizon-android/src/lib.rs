//! Android's native entry point: the game as a NativeActivity cdylib.
#![cfg(target_os = "android")]

use winit::platform::android::activity::AndroidApp;

/// Android's entry point, called by the `android-activity` NativeActivity glue.
///
/// There is no command line here: the app's private folder is the game's
/// home and the prepared 26.3 resources live under it.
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
        .unwrap_or_else(|| std::path::PathBuf::from("/data/local/tmp/horizon"));
    let resources = data.join(".local/horizon-client/26.3");
    horizon_client::entry::set_android_app(app);
    let args = [
        std::ffi::OsString::from("--game-dir"),
        data.clone().into_os_string(),
        std::ffi::OsString::from("--home"),
        data.clone().into_os_string(),
        std::ffi::OsString::from("--resources"),
        resources.into_os_string(),
    ];
    horizon_game::run_main(|| horizon_game::main_with(args));
    // The engine starts once per process (its hooks are sealed and the code runtime is
    // set), so this process cannot resume, though Android may call `android_main` again
    // when the activity comes back: end it here and let a resume start a fresh one.
    std::process::exit(0);
}
