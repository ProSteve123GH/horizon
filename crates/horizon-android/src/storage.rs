//! Where the app may keep its files on Android.
//!
//! The launcher writes the launch request; [`shared_storage_root`] is the part of the
//! filesystem the game also accepts paths in besides the app's own folders.

// On the host only the tests call it: the game's entry point is Android-only.
#![cfg_attr(not(target_os = "android"), allow(dead_code))]

use std::path::{Path, PathBuf};

/// The shared storage root above an app's external files folder.
///
/// Android gives an app `/storage/emulated/<user>/Android/data/<package>/files`
/// (the user is not always 0: work profiles and extra users have their own), so
/// everything before the `Android` component is the shared storage the player sees,
/// e.g. `/storage/emulated/0`. Without an external folder, or with one that has no
/// `Android` component, `EXTERNAL_STORAGE` stands in when the system sets it.
pub(crate) fn shared_storage_root(external_files: Option<&Path>) -> Option<PathBuf> {
    external_files
        .and_then(root_before_android)
        .or_else(|| std::env::var("EXTERNAL_STORAGE").ok().map(PathBuf::from))
}

/// [`path`](Path) without its `Android/...` tail; `None` when it has no `Android` component
/// or nothing before it.
fn root_before_android(path: &Path) -> Option<PathBuf> {
    let mut root = PathBuf::new();
    for component in path.components() {
        if component.as_os_str() == "Android" {
            return (!root.as_os_str().is_empty()).then_some(root);
        }
        root.push(component);
    }
    None
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn the_shared_root_is_cut_before_android() {
        assert_eq!(
            root_before_android(Path::new(
                "/storage/emulated/0/Android/data/dev.horizon.android/files"
            )),
            Some(PathBuf::from("/storage/emulated/0"))
        );
    }

    #[test]
    fn another_user_keeps_its_own_root() {
        // The user number is part of the path: a work profile or second user is not user 0.
        assert_eq!(
            root_before_android(Path::new(
                "/storage/emulated/10/Android/data/dev.horizon.android/files"
            )),
            Some(PathBuf::from("/storage/emulated/10"))
        );
    }

    #[test]
    fn a_path_without_android_has_no_root() {
        assert_eq!(
            root_before_android(Path::new("/data/user/0/dev.horizon.android/files")),
            None
        );
    }

    #[test]
    fn a_path_starting_with_android_has_no_root() {
        assert_eq!(root_before_android(Path::new("Android/data/files")), None);
    }

    #[test]
    fn an_external_folder_is_cut_before_the_environment_fallback() {
        // A path with `Android` is used as is, whatever EXTERNAL_STORAGE says.
        assert_eq!(
            shared_storage_root(Some(Path::new(
                "/sdcard/Android/data/dev.horizon.android/files"
            ))),
            Some(PathBuf::from("/sdcard"))
        );
    }
}
