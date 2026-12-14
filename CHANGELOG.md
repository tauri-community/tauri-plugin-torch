# Changelog

## 1.0.1

### Documentation

- The README and the JSDoc examples now use the published npm package name, `@tauri-community/plugin-torch` (#10). The 1.0.0 crate on crates.io showed `@tauri-community/tauri-plugin-torch`, which doesn't exist.

### Changed

- CI workflows use the Node 24 versions of `actions/checkout` and `actions/setup-node` (#9).

## 1.0.0

### Breaking changes

- The JS package moved from `@sosweetham/tauri-plugin-torch-api` to `@tauri-community/plugin-torch` (#7). Update your dependency and imports. The old package is deprecated.
- Android `minSdk` is now 24 (was 21), the minimum Tauri supports (#2).
- `enable`, `disable` and `toggle()` now reject when the torch can't be changed, instead of failing silently (#2).
- The Rust `Error` enum has a new `InvalidLevel` variant and isn't `#[non_exhaustive]`, so a `match` that lists every variant needs a new arm (#6).

### Added

- `enable()`, `disable()`, `isAvailable()` and `isEnabled()`. `toggle()` with no argument flips the torch (#2).
- Torch level (brightness) control: `setLevel(level)`, `getLevel()`, `isLevelSupported()` and `enable({ level })`, with the level normalised to `0 < level <= 1` (#6). The Rust equivalents are `set_level`, `get_level` and `is_level_supported` on `TorchExt`.
  - iOS: `setTorchModeOn(level:)`, where `1` maps to the brightest level available.
  - Android: API 33+ on devices whose flash has more than one strength level. Below that, `isLevelSupported()` is `false`.
  - Desktop: not supported.
- On Android, the torch works while a barcode scan is running: it goes through the scanner's camera, which needs `tauri-plugin-barcode-scanner` **2.5.3 or newer** (#2). Level control during a scan needs the CameraX version that scanner ships.
- New commands are in the default permission set: `enable`, `disable`, `is-available`, `is-enabled`, `set-level`, `get-level` and `is-level-supported`.
- crates.io and npm packages are published from GitHub releases (#7).

### Changed

- `isEnabled()` and `check()` read the hardware state on Android and iOS. `check()` used to return a flag cached by the plugin, which went stale when the system or another app changed the torch (#2).
- iOS checks that the device has a usable torch before turning it on (#2, #6).
- On desktop, `enable` and `disable` return an `Unsupported` error, and the other functions report the torch as off (#2).

### Deprecated

- `toggle(value)` and `check()`. Use `enable()`/`disable()` and `isEnabled()` instead. They still work, and the Rust `check()` emits a deprecation warning (#2).

## 0.1.0

- Initial release: `toggle(value)` and `check()` on Android and iOS.
