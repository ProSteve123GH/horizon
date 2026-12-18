# android-activity

Upstream: [rust-mobile/android-activity](https://github.com/rust-mobile/android-activity),
version 0.6.1, copied from the crates.io source (`Cargo.toml.orig`, `.cargo-ok` and
`.cargo_vcs_info.json` dropped). Licensed MIT OR Apache-2.0; see `LICENSE`, `LICENSE-MIT` and
`LICENSE-APACHE`.

The thread that runs `android_main` (and with it winit's event loop) is started by the NativeActivity
glue with `std::thread::spawn`, whose default stack on Android is 2 MiB. Horizon's guest needs
128 MiB of stack plus host headroom (`horizon-guest-stack`'s `GUEST_STACK_BYTES + HOST_HEADROOM`),
so `src/native_activity/glue.rs` spawns it with `std::thread::Builder::stack_size(136 MiB)`
instead. That is the only change.

Drop this folder and the `[patch.crates-io]` entry once android-activity upstream sizes its main
thread for the guest.
