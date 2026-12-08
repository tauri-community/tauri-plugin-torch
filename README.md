# Tauri Plugin Torch

This project is a Tauri plugin which allows for flash control on iOS and Android devices with a consistent API.

On Android, turning on the torch while another component holds the camera
normally fails. This plugin also works while a
[barcode scanner](#barcode-scanner) scan is running, so apps can offer a
flashlight button in their scanning UI.

| Platform | Supported |
| -------- | --------- |
| Linux    | x         |
| Windows  | x         |
| macOS    | x         |
| Android  | ✓         |
| iOS      | ✓         |

## Install

Add the Rust crate to your app:

`src-tauri/Cargo.toml`

```toml
[dependencies]
tauri-plugin-torch = "0.1"
# alternatively with Git:
tauri-plugin-torch = { git = "https://github.com/tauri-community/tauri-plugin-torch" }
```

And the JavaScript guest bindings:

```sh
pnpm add @tauri-community/tauri-plugin-torch-api
# or
npm add @tauri-community/tauri-plugin-torch-api
# or
yarn add @tauri-community/tauri-plugin-torch-api
```

## Usage

Register the plugin with Tauri:

`src-tauri/src/lib.rs`

```rust
#[cfg_attr(mobile, tauri::mobile_entry_point)]
pub fn run() {
    tauri::Builder::default()
        .plugin(tauri_plugin_torch::init())
        .run(tauri::generate_context!())
        .expect("error while running tauri application");
}
```

Then allow its commands in your capability:

`src-tauri/capabilities/default.json`

```json
{
    "permissions": ["core:default", "torch:default"]
}
```

## API

### Available Commands

```ts
import {
    disable,
    enable,
    isAvailable,
    isEnabled,
    toggle,
} from "@tauri-community/tauri-plugin-torch-api";

if (await isAvailable()) {
    await enable();
    console.log(await isEnabled()); // true
    await toggle(); // returns false, the torch is now off
    await disable();
}
```

`enable`, `disable` and `toggle()` reject when the device has no torch, the
torch is temporarily unavailable (e.g. the device is overheating) or the camera
is held by another app. On desktop, `isAvailable` and `isEnabled` return
`false` and `enable`, `disable` and `toggle()` reject.

`toggle(value)` and `check()` from earlier versions still work but are
deprecated: use `enable`/`disable` and `isEnabled` instead. As before, they
resolve to `null` instead of rejecting when the device has no torch.

`isEnabled` reads the hardware state, so it also reflects the torch being
turned off by the system or another app.

On iOS, apps can't see the torch state set by Control Center or another app:
while the flashlight is on from there, `isEnabled` returns `false` and `toggle`
tries to turn the torch on.

### Torch level (brightness)

```ts
import {
    enable,
    getLevel,
    isLevelSupported,
    setLevel,
} from "@tauri-community/tauri-plugin-torch-api";

if (await isLevelSupported()) {
    await setLevel(0.25); // turns the torch on at a quarter strength
    await setLevel(1); // brightest, the torch stays on
    console.log(await getLevel()); // 1
    await enable({ level: 0.5 }); // same as setLevel(0.5)
}
```

Levels are normalised to `0 < level <= 1` and mapped to each device's own
range, with `1` the brightest the torch can currently go. `setLevel` turns the
torch on if it is off. It rejects levels out of range (including `0`: use
`disable()` to turn the torch off), and rejects when the level can't be
controlled.

`getLevel` returns the current level while the torch is on, `0` while it is
off, and `null` when the level can't be controlled. Devices only have a limited
number of steps, so it can return a slightly different value than the one set.

Platform support:

-   **iOS**: every device with a torch. While the device is hot, iOS can cap
    the torch below full brightness; `1` always maps to the brightest level
    still available.
-   **Android**: Android 13 (API 33) or newer, on devices whose flash unit has
    more than one strength level. On older versions and single-level flash
    units `isLevelSupported()` returns `false`.
-   **Desktop**: not supported. `isLevelSupported()` returns `false`,
    `getLevel()` returns `null` and `setLevel` rejects.

The level is the torch's brightness only. Beam width (how wide or narrow the
light is) can't be controlled on either platform: iOS 18 offers it on iPhones
with an Adaptive True Tone flash (iPhone 14 Pro and later) only through the
Dynamic Island, and neither AVFoundation, Android's camera2 nor CameraX has a
public API for it.

On Android, `enable()` and `toggle()` turn the torch on at the device's
default level, which can be lower than the brightest, and turning the torch off
resets the level to that default. On iOS they turn it on at the brightest level.

During a [barcode scan](#barcode-scanner) on Android, the level goes through
the scanner's camera (CameraX 1.5 or newer, which
`tauri-plugin-barcode-scanner` 2.5.3+ ships), so support can differ from
outside a scan: call `isLevelSupported()` again once the scan has started.

### Barcode scanner

The torch can be controlled while a
[tauri-plugin-barcode-scanner](https://github.com/tauri-apps/plugins-workspace/tree/v2/plugins/barcode-scanner)
scan is running, e.g. to add a flashlight button to the scanning UI so codes
can be read in the dark.

On Android the scanner holds the camera during a scan, and the system rejects
regular torch requests while it does. This plugin detects an active scan and
drives the torch through the scanner's camera instead, which needs
`tauri-plugin-barcode-scanner` **2.5.3 or newer**. With older versions,
`enable`, `disable` and `toggle()` reject with "the camera is in use by
another app" while scanning. iOS has no such restriction and works with any
version.

1. Install and register both plugins. The barcode scanner only builds for
   Android and iOS, and the torch only does something there, so add both as
   mobile-only dependencies (instead of the regular `[dependencies]` entry from
   [Install](#install)):

    `src-tauri/Cargo.toml`

    ```toml
    [target.'cfg(any(target_os = "android", target_os = "ios"))'.dependencies]
    tauri-plugin-barcode-scanner = "2.5.3"
    tauri-plugin-torch = "0.1"
    ```

    Then register them on the mobile-only branch of your builder:

    `src-tauri/src/lib.rs`

    ```rust
    #[cfg_attr(mobile, tauri::mobile_entry_point)]
    pub fn run() {
        let builder = tauri::Builder::default();

        #[cfg(mobile)]
        let builder = builder
            .plugin(tauri_plugin_barcode_scanner::init())
            .plugin(tauri_plugin_torch::init());

        builder
            .run(tauri::generate_context!())
            .expect("error while running tauri application");
    }
    ```

    And install both guest bindings:

    ```sh
    pnpm add @tauri-apps/plugin-barcode-scanner @tauri-community/tauri-plugin-torch-api
    ```

    If you also need the torch commands on desktop (where they report the torch
    as off), keep `tauri-plugin-torch` in the regular `[dependencies]` and
    register it outside the `#[cfg(mobile)]` branch instead.

2. Allow both plugins' commands. Neither is registered on desktop, so enable
   them in a mobile-only capability (and leave `torch:default` out of your
   desktop capability):

    `src-tauri/capabilities/mobile.json`

    ```json
    {
        "identifier": "mobile",
        "platforms": ["android", "iOS"],
        "windows": ["main"],
        "permissions": ["barcode-scanner:default", "torch:default"]
    }
    ```

3. Scan with `windowed: true` so your webview UI, including the torch button,
   stays visible on top of the camera preview (the scanner makes the webview
   transparent; see the barcode scanner docs for the styling this needs), and
   call the torch API while the scan is pending:

    ```ts
    import {
        cancel,
        Format,
        requestPermissions,
        scan,
    } from "@tauri-apps/plugin-barcode-scanner";
    import { isAvailable, toggle } from "@tauri-community/tauri-plugin-torch-api";

    async function startScan() {
        if ((await requestPermissions()) !== "granted") return;

        // show the torch button only on devices that have a torch
        torchButton.hidden = !(await isAvailable());

        try {
            const result = await scan({ windowed: true, formats: [Format.QRCode] });
            console.log(result.content);
        } finally {
            torchButton.hidden = true;
        }
    }

    torchButton.onclick = async () => {
        const on = await toggle();
        torchButton.textContent = on ? "Torch off" : "Torch on";
    };

    cancelButton.onclick = () => cancel();
    ```

The torch goes off together with the camera when the scan finishes or is
cancelled. `isEnabled` reads the hardware state, so it reports that too; use it
instead of tracking the state yourself if your UI outlives the scan. To turn
the torch off before the scan ends, call `disable()`.

The
[plugins-workspace API example](https://github.com/tauri-apps/plugins-workspace/blob/v2/examples/api/src/views/Scanner.svelte)
shows a full scanner UI with a torch button.

### Rust

The Rust API is available through the `TorchExt` trait:

```rust
use tauri_plugin_torch::TorchExt;

if app.torch().is_available()? {
    app.torch().enable()?;
}

if app.torch().is_level_supported()? {
    app.torch().set_level(0.5)?;
    let level: Option<f64> = app.torch().get_level()?;
}
```

`set_level` returns `Error::InvalidLevel` for a level outside `0 < level <= 1`.

### Default Permission

This permission set configures which
torch features are by default exposed.

#### Granted Permissions

It allows access to all torch commands.

#### This default permission set includes the following:

-   `allow-check`
-   `allow-disable`
-   `allow-enable`
-   `allow-get-level`
-   `allow-is-available`
-   `allow-is-enabled`
-   `allow-is-level-supported`
-   `allow-set-level`
-   `allow-toggle`

### Permission Table

<table>
<tr>
<th>Identifier</th>
<th>Description</th>
</tr>


<tr>
<td>

`torch:allow-check`

</td>
<td>

Enables the check command without any pre-configured scope.

</td>
</tr>

<tr>
<td>

`torch:deny-check`

</td>
<td>

Denies the check command without any pre-configured scope.

</td>
</tr>

<tr>
<td>

`torch:allow-disable`

</td>
<td>

Enables the disable command without any pre-configured scope.

</td>
</tr>

<tr>
<td>

`torch:deny-disable`

</td>
<td>

Denies the disable command without any pre-configured scope.

</td>
</tr>

<tr>
<td>

`torch:allow-enable`

</td>
<td>

Enables the enable command without any pre-configured scope.

</td>
</tr>

<tr>
<td>

`torch:deny-enable`

</td>
<td>

Denies the enable command without any pre-configured scope.

</td>
</tr>

<tr>
<td>

`torch:allow-get-level`

</td>
<td>

Enables the get_level command without any pre-configured scope.

</td>
</tr>

<tr>
<td>

`torch:deny-get-level`

</td>
<td>

Denies the get_level command without any pre-configured scope.

</td>
</tr>

<tr>
<td>

`torch:allow-is-available`

</td>
<td>

Enables the is_available command without any pre-configured scope.

</td>
</tr>

<tr>
<td>

`torch:deny-is-available`

</td>
<td>

Denies the is_available command without any pre-configured scope.

</td>
</tr>

<tr>
<td>

`torch:allow-is-enabled`

</td>
<td>

Enables the is_enabled command without any pre-configured scope.

</td>
</tr>

<tr>
<td>

`torch:deny-is-enabled`

</td>
<td>

Denies the is_enabled command without any pre-configured scope.

</td>
</tr>

<tr>
<td>

`torch:allow-is-level-supported`

</td>
<td>

Enables the is_level_supported command without any pre-configured scope.

</td>
</tr>

<tr>
<td>

`torch:deny-is-level-supported`

</td>
<td>

Denies the is_level_supported command without any pre-configured scope.

</td>
</tr>

<tr>
<td>

`torch:allow-set-level`

</td>
<td>

Enables the set_level command without any pre-configured scope.

</td>
</tr>

<tr>
<td>

`torch:deny-set-level`

</td>
<td>

Denies the set_level command without any pre-configured scope.

</td>
</tr>

<tr>
<td>

`torch:allow-toggle`

</td>
<td>

Enables the toggle command without any pre-configured scope.

</td>
</tr>

<tr>
<td>

`torch:deny-toggle`

</td>
<td>

Denies the toggle command without any pre-configured scope.

</td>
</tr>
</table>

# Contribution

## Notes

1. Be sure to deploy the app using `pnpm tauri [android|ios] dev` to get the best experience. The IDEs are not aware of the Tauri build process and will not work as expected.
2. Do it beforehand development because otherwise tauri packages will not be generated for the swift and kotlin code.

### Development Troubleshooting

-   Be sure to open the `android` and `ios` folders in their respective IDEs (Android Studio and XCode) to get the best development experience.
-   Do not deploy the app using the buttons provided in the IDEs, use the Tauri CLI instead. The IDEs are not aware of the Tauri build process and will not work as expected.
-   You must build the plugin and guest-js before deploying the app using `cargo build` and `pnpm build` respectively.
-   The tauri imports may give import errors in the IDEs if you dont use the plugin and deploy the app first.

## Looking for

-   Automated Testing Suite - Implementation for testing suite of the plugin would be highly appreciated
-   Documentation - Doc comments are lackluster rn for a library project

## Physical Testing

I have tested the plugin on a Pixel 8 Pro (Android 15) and iPhone 13 (iOS 18) and it works as expected. The implementations are really generic and should work on all devices. If you have a device that is not working, please open an issue.
