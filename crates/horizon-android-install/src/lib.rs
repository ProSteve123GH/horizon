//! Android's installer library: the launcher loads it to prepare the game bundle.
//! The work is `horizon_prepare::install`; this crate only carries it over JNI.
mod request;

pub use request::InstallRequest;

#[cfg(target_os = "android")]
mod jni;
