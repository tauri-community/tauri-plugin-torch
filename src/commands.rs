use tauri::{command, AppHandle, Runtime};

use crate::{models::*, Result, TorchExt};

#[derive(serde::Serialize)]
pub(crate) struct AvailableResponse {
    available: bool,
}

#[derive(serde::Serialize)]
pub(crate) struct EnabledResponse {
    enabled: bool,
}

#[derive(serde::Serialize)]
pub(crate) struct LevelResponse {
    level: Option<f64>,
}

#[derive(serde::Serialize)]
pub(crate) struct LevelSupportedResponse {
    supported: bool,
}

#[command]
pub(crate) async fn enable<R: Runtime>(app: AppHandle<R>, level: Option<f64>) -> Result<()> {
    match level {
        Some(level) => app.torch().set_level(level),
        None => app.torch().enable(),
    }
}

#[command]
pub(crate) async fn disable<R: Runtime>(app: AppHandle<R>) -> Result<()> {
    app.torch().disable()
}

#[command]
pub(crate) async fn toggle<R: Runtime>(
    app: AppHandle<R>,
    payload: Option<TorchRequest>,
) -> Result<TorchResponse> {
    app.torch()
        .toggle(payload.unwrap_or(TorchRequest { value: None }))
}

#[command]
pub(crate) async fn check<R: Runtime>(app: AppHandle<R>) -> Result<TorchResponse> {
    #[allow(deprecated)]
    app.torch().check()
}

#[command]
pub(crate) async fn is_available<R: Runtime>(app: AppHandle<R>) -> Result<AvailableResponse> {
    app.torch()
        .is_available()
        .map(|available| AvailableResponse { available })
}

#[command]
pub(crate) async fn is_enabled<R: Runtime>(app: AppHandle<R>) -> Result<EnabledResponse> {
    app.torch()
        .is_enabled()
        .map(|enabled| EnabledResponse { enabled })
}

#[command]
pub(crate) async fn set_level<R: Runtime>(app: AppHandle<R>, level: f64) -> Result<()> {
    app.torch().set_level(level)
}

#[command]
pub(crate) async fn get_level<R: Runtime>(app: AppHandle<R>) -> Result<LevelResponse> {
    app.torch().get_level().map(|level| LevelResponse { level })
}

#[command]
pub(crate) async fn is_level_supported<R: Runtime>(
    app: AppHandle<R>,
) -> Result<LevelSupportedResponse> {
    app.torch()
        .is_level_supported()
        .map(|supported| LevelSupportedResponse { supported })
}
