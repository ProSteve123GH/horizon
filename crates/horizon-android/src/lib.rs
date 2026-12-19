//! Android's native entry point: the game as a NativeActivity cdylib, and the launch request
//! the launcher writes for it ([`LaunchRequest`]).

mod request;
mod storage;

pub use request::{LaunchRequest, SCHEMA};

#[cfg(target_os = "android")]
mod android;
