use serde::{de::DeserializeOwned, Deserialize, Serialize};
use tauri::{
    plugin::{PluginApi, PluginHandle},
    AppHandle, Runtime,
};

use crate::{models::*, Result};

#[cfg(target_os = "android")]
const PLUGIN_IDENTIFIER: &str = "com.plugin.torch";

#[cfg(target_os = "ios")]
tauri::ios_plugin_binding!(init_plugin_torch);

// initializes the Kotlin or Swift plugin classes
pub fn init<R: Runtime, C: DeserializeOwned>(
    _app: &AppHandle<R>,
    api: PluginApi<R, C>,
) -> Result<Torch<R>> {
    #[cfg(target_os = "android")]
    let handle = api.register_android_plugin(PLUGIN_IDENTIFIER, "TorchPlugin")?;
    #[cfg(target_os = "ios")]
    let handle = api.register_ios_plugin(init_plugin_torch)?;
    Ok(Torch(handle))
}

#[derive(Deserialize)]
struct AvailableResponse {
    available: bool,
}

#[derive(Deserialize)]
struct EnabledResponse {
    enabled: bool,
}

#[derive(Serialize)]
struct LevelRequest {
    level: f64,
}

#[derive(Deserialize)]
struct LevelResponse {
    level: Option<f64>,
}

#[derive(Deserialize)]
struct LevelSupportedResponse {
    supported: bool,
}

/// Access to the torch APIs.
pub struct Torch<R: Runtime>(PluginHandle<R>);

impl<R: Runtime> Torch<R> {
    /// Turns the torch on.
    ///
    /// # Errors
    ///
    /// Returns [`Error::PluginInvoke`](crate::Error::PluginInvoke) if the device has no torch,
    /// the torch is temporarily unavailable (e.g. the device is overheating) or the camera is
    /// held by another app.
    pub fn enable(&self) -> Result<()> {
        self.0.run_mobile_plugin("enable", ()).map_err(Into::into)
    }

    /// Turns the torch off.
    ///
    /// # Errors
    ///
    /// Same as [`Self::enable`].
    pub fn disable(&self) -> Result<()> {
        self.0.run_mobile_plugin("disable", ()).map_err(Into::into)
    }

    /// Turns the torch on or off when `payload.value` is set, and flips it otherwise. The
    /// response holds the new state.
    ///
    /// When `payload.value` is set and the device has no torch, this returns `false` instead of
    /// an error.
    ///
    /// # Errors
    ///
    /// Same as [`Self::enable`].
    pub fn toggle(&self, payload: TorchRequest) -> Result<TorchResponse> {
        let enabled = match payload.value {
            Some(_) if !self.is_available()? => false,
            Some(true) => self.enable().map(|()| true)?,
            Some(false) => self.disable().map(|()| false)?,
            None => {
                self.0
                    .run_mobile_plugin::<EnabledResponse>("toggle", ())?
                    .enabled
            }
        };
        Ok(TorchResponse {
            value: Some(enabled),
        })
    }

    /// Whether the torch is currently on.
    #[deprecated = "use `is_enabled` instead"]
    pub fn check(&self) -> Result<TorchResponse> {
        self.is_enabled().map(|enabled| TorchResponse {
            value: Some(enabled),
        })
    }

    /// Whether the device has a torch.
    pub fn is_available(&self) -> Result<bool> {
        self.0
            .run_mobile_plugin::<AvailableResponse>("isAvailable", ())
            .map(|r| r.available)
            .map_err(Into::into)
    }

    /// Whether the torch is currently on. Reads the hardware state, so it also reflects the torch
    /// being turned off by the system or another app.
    pub fn is_enabled(&self) -> Result<bool> {
        self.0
            .run_mobile_plugin::<EnabledResponse>("isEnabled", ())
            .map(|r| r.enabled)
            .map_err(Into::into)
    }

    /// Turns the torch on at `level`, in `0 < level <= 1`, or changes the level if it is already
    /// on. The level is mapped to the device's own range: `1` is the brightest the torch can
    /// currently go and small values the dimmest.
    ///
    /// On Android, [`Self::enable`] and [`Self::toggle`] turn the torch on at the device's default
    /// level, which can be lower than `1`, and turning the torch off resets its level to that
    /// default. On iOS they turn it on at the brightest level.
    ///
    /// # Errors
    ///
    /// Returns [`Error::InvalidLevel`](crate::Error::InvalidLevel) if `level` is out of range,
    /// and [`Error::PluginInvoke`](crate::Error::PluginInvoke) if the level can't be controlled
    /// (see [`Self::is_level_supported`]) or in the cases [`Self::enable`] fails.
    pub fn set_level(&self, level: f64) -> Result<()> {
        crate::validate_level(level)?;
        self.0
            .run_mobile_plugin("setLevel", LevelRequest { level })
            .map_err(Into::into)
    }

    /// The torch level, in `0 < level <= 1` while the torch is on and `0` while it is off, or
    /// `None` when the level can't be controlled (see [`Self::is_level_supported`]).
    ///
    /// Levels set with [`Self::set_level`] are rounded to the steps the device supports, so this
    /// can differ slightly from the level that was set.
    pub fn get_level(&self) -> Result<Option<f64>> {
        self.0
            .run_mobile_plugin::<LevelResponse>("getLevel", ())
            .map(|r| r.level)
            .map_err(Into::into)
    }

    /// Whether the torch level can be controlled with [`Self::set_level`].
    ///
    /// Always `true` on iOS devices with a torch. On Android it needs Android 13 (API 33) or newer
    /// and a flash unit with more than one strength level; during a barcode scan it depends on
    /// the scanner's camera instead.
    pub fn is_level_supported(&self) -> Result<bool> {
        self.0
            .run_mobile_plugin::<LevelSupportedResponse>("isLevelSupported", ())
            .map(|r| r.supported)
            .map_err(Into::into)
    }
}
