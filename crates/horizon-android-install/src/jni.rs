//! The JNI exports Kotlin's `dev.horizon.android.install.NativeInstall` declares.
//!
//! The launcher loads the library, hands one install request to `prepare`, and gets the reply
//! objects of [`crate::request`] back. Progress and log lines go to the listener's
//! `onProgress(Float, String)`: the float is the fraction done, the string the same update as
//! [`progress_json`] (a `message` field the launcher can show). A listener that throws is not
//! fatal: its exception is cleared and the install goes on.

use std::cell::{Cell, RefCell};
use std::path::Path;
use std::sync::atomic::{AtomicBool, Ordering};

use jni::JNIEnv;
use jni::objects::{JClass, JObject, JString, JValue};
use jni::sys::jstring;

use crate::InstallRequest;
use crate::request::{done_json, error_json, progress_json};
use horizon_prepare::{install, InstallOptions};

/// One install at a time: the launcher installs from one screen, and two at once would write
/// into the same folders.
static RUNNING: AtomicBool = AtomicBool::new(false);

/// Set by `cancel` and checked by the install between files; an install clears it when it starts.
static CANCELLED: AtomicBool = AtomicBool::new(false);

/// The ABI this library was built for, as Android names it.
// The JVM looks this up by the symbol name, called from Kotlin's NativeInstall class.
#[unsafe(no_mangle)]
pub extern "system" fn Java_dev_horizon_android_install_NativeInstall_abi<'local>(
    env: JNIEnv<'local>,
    _: JClass<'local>,
) -> jstring {
    let abi = match std::env::consts::ARCH {
        "aarch64" => "arm64-v8a",
        "x86_64" => "x86_64",
        "arm" => "armeabi-v7a",
        "x86" => "x86",
        other => other,
    };
    match env.new_string(abi) {
        Ok(abi) => abi.into_raw(),
        // An exception (out of memory) is pending: returning null lets it reach Java.
        Err(_) => std::ptr::null_mut(),
    }
}

/// Prepares the bundle: parses the request JSON, installs with `horizon_prepare::install`, and
/// returns [`done_json`] or [`error_json`].
// The JVM looks this up by the symbol name, called from Kotlin's NativeInstall class.
#[unsafe(no_mangle)]
pub extern "system" fn Java_dev_horizon_android_install_NativeInstall_prepare<'local>(
    mut env: JNIEnv<'local>,
    _: JClass<'local>,
    request: JString<'local>,
    listener: JObject<'local>,
) -> jstring {
    let request: String = match env.get_string(&request) {
        Ok(text) => text.into(),
        Err(error) => {
            clear_exception(&mut env);
            let text = error_json(&format!("Cannot read the install request: {error}"));
            return reply(&mut env, &text);
        }
    };
    let request = match InstallRequest::parse(&request) {
        Ok(request) => request,
        Err(error) => return reply(&mut env, &error_json(&error)),
    };
    // Clear a cancel left from an earlier install before claiming the slot: a cancel arriving
    // after this point (even while this install is starting) is seen and stops it.
    CANCELLED.store(false, Ordering::SeqCst);
    if RUNNING.swap(true, Ordering::SeqCst) {
        return reply(&mut env, &error_json("Another install is already running"));
    }
    let options = InstallOptions {
        root: request.root,
        minecraft_dir: request.minecraft_dir,
        engine_data: request.engine_data,
        output: request.output,
        extras: request.extras,
    };
    // The listener calls need the env mutably, but `install` takes both callbacks at once:
    // the RefCell shares it between them, and each call borrows it only for its JNI call.
    let env = RefCell::new(env);
    let fraction = Cell::new(0.0f32);
    let message = RefCell::new(String::new());
    let result = {
        let progress = |value: f32| {
            fraction.set(value);
            let update = progress_json(value, message.borrow().as_str());
            notify(&env, &listener, value, &update);
        };
        let log = |line: &str| {
            *message.borrow_mut() = line.to_owned();
            let value = fraction.get();
            let update = progress_json(value, line);
            notify(&env, &listener, value, &update);
        };
        install(&options, &log, &progress, &CANCELLED)
    };
    RUNNING.store(false, Ordering::SeqCst);
    let mut env = env.into_inner();
    match result {
        Ok(output) => {
            let (files, bytes) = bundle_size(&output);
            reply(&mut env, &done_json(&output, files, bytes))
        }
        Err(error) => reply(&mut env, &error_json(&error)),
    }
}

/// Stops the install in progress, if any: it returns a cancelled error between files.
// The JVM looks this up by the symbol name, called from Kotlin's NativeInstall class.
#[unsafe(no_mangle)]
pub extern "system" fn Java_dev_horizon_android_install_NativeInstall_cancel<'local>(
    _env: JNIEnv<'local>,
    _: JClass<'local>,
) {
    CANCELLED.store(true, Ordering::SeqCst);
}

/// Calls the listener's `onProgress(Float, String)` with one update. A failure is logged and
/// dropped: the install must not stop because the launcher's UI did.
fn notify(env: &RefCell<JNIEnv<'_>>, listener: &JObject<'_>, fraction: f32, update: &str) {
    let mut env = env.borrow_mut();
    let message = match env.new_string(update) {
        Ok(message) => JObject::from(message),
        Err(error) => {
            log::warn!("The install listener got no update: {error}");
            clear_exception(&mut env);
            return;
        }
    };
    let result = env.call_method(
        listener,
        "onProgress",
        "(FLjava/lang/String;)V",
        &[JValue::Float(fraction), JValue::Object(&message)],
    );
    if let Err(error) = result {
        log::warn!("The install listener failed: {error}");
    }
    // The callback's exception (or the call's own failure) stays pending otherwise, and the
    // next JNI call would be invalid: clear it.
    clear_exception(&mut env);
    // One local reference per update would otherwise pile up until the native method returns.
    let _ = env.delete_local_ref(message);
}

/// Clears a pending Java exception, if there is one.
fn clear_exception(env: &mut JNIEnv<'_>) {
    if env.exception_check().unwrap_or(true) {
        let _ = env.exception_clear();
    }
}

/// The reply string as a JNI string; null (with the exception pending) when Java is out of memory.
fn reply(env: &mut JNIEnv<'_>, text: &str) -> jstring {
    match env.new_string(text) {
        Ok(text) => text.into_raw(),
        Err(error) => {
            log::warn!("Cannot hand the install reply back: {error}");
            clear_exception(env);
            std::ptr::null_mut()
        }
    }
}

/// The files in the finished bundle and their total size, for the reply.
fn bundle_size(root: &Path) -> (u64, u64) {
    let mut files = 0u64;
    let mut bytes = 0u64;
    let mut folders = vec![root.to_path_buf()];
    while let Some(folder) = folders.pop() {
        let Ok(entries) = std::fs::read_dir(&folder) else {
            continue;
        };
        for entry in entries.flatten() {
            let Ok(kind) = entry.file_type() else {
                continue;
            };
            if kind.is_dir() {
                folders.push(entry.path());
            } else if kind.is_file() {
                files += 1;
                bytes += entry.metadata().map(|metadata| metadata.len()).unwrap_or(0);
            }
        }
    }
    (files, bytes)
}
