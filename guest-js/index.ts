/**
 * Control the device flashlight (torch) on Android and iOS.
 *
 * On Android the torch keeps working while the barcode scanner plugin holds the camera.
 *
 * @module
 */

import { invoke } from "@tauri-apps/api/core";

/** Options for {@link enable}. */
export interface EnableOptions {
    /**
     * The torch level, in `0 < level <= 1`. When set, `enable` behaves like {@link setLevel}, and
     * rejects where the level can't be controlled.
     */
    level?: number;
}

/**
 * Turns the torch on.
 *
 * Rejects if the device has no torch, the torch is temporarily unavailable (e.g. the device is
 * overheating) or the camera is held by another app.
 *
 * Without a level, Android turns the torch on at the device's default level, which can be lower
 * than the brightest one, and iOS at the brightest level.
 *
 * @example
 * ```typescript
 * import { enable } from '@tauri-community/tauri-plugin-torch-api'
 * await enable()
 * // at half strength, where supported
 * await enable({ level: 0.5 })
 * ```
 */
export async function enable(options?: EnableOptions): Promise<void> {
    await invoke("plugin:torch|enable", { level: options?.level });
}

/**
 * Turns the torch off.
 *
 * Rejects in the same cases as {@link enable}.
 *
 * @example
 * ```typescript
 * import { disable } from '@tauri-community/tauri-plugin-torch-api'
 * await disable()
 * ```
 */
export async function disable(): Promise<void> {
    await invoke("plugin:torch|disable");
}

/**
 * Flips the torch.
 *
 * Rejects in the same cases as {@link enable}.
 *
 * @example
 * ```typescript
 * import { toggle } from '@tauri-community/tauri-plugin-torch-api'
 * const on = await toggle()
 * ```
 *
 * @returns Whether the torch is now on.
 */
export async function toggle(): Promise<boolean>;
/**
 * Turns the torch on (`true`) or off (`false`).
 *
 * Resolves to `null` instead of rejecting when the device has no torch.
 *
 * @deprecated Use {@link enable} or {@link disable} instead.
 *
 * @returns `true` if the torch is now on, `null` otherwise.
 */
export async function toggle(value: boolean): Promise<boolean | null>;
export async function toggle(value?: boolean): Promise<boolean | null> {
    const r = await invoke<{ value?: boolean }>("plugin:torch|toggle", {
        payload: { value },
    });
    if (value === undefined) {
        return r.value ?? false;
    }
    return r.value ? r.value : null;
}

/**
 * Whether the torch is currently on.
 *
 * @deprecated Use {@link isEnabled} instead.
 *
 * @returns `true` if the torch is on, `null` otherwise.
 */
export async function check(): Promise<boolean | null> {
    return await invoke<{ value?: boolean }>("plugin:torch|check", {
        payload: {},
    }).then((r) => (r.value ? r.value : null));
}

/**
 * Whether the device has a torch.
 *
 * @example
 * ```typescript
 * import { isAvailable } from '@tauri-community/tauri-plugin-torch-api'
 * if (await isAvailable()) {
 *   // show the torch button
 * }
 * ```
 */
export async function isAvailable(): Promise<boolean> {
    return await invoke<{ available: boolean }>(
        "plugin:torch|is_available",
    ).then((r) => r.available);
}

/**
 * Whether the torch is currently on.
 *
 * This reads the hardware state, so it also reflects the torch being turned off by the system,
 * another app, or a barcode scan ending.
 *
 * On iOS, the torch turned on from Control Center or by another app is not visible to the app,
 * so this returns `false` for it.
 *
 * @example
 * ```typescript
 * import { isEnabled } from '@tauri-community/tauri-plugin-torch-api'
 * const on = await isEnabled()
 * ```
 */
export async function isEnabled(): Promise<boolean> {
    return await invoke<{ enabled: boolean }>("plugin:torch|is_enabled").then(
        (r) => r.enabled,
    );
}

/**
 * Turns the torch on at `level`, or changes its level if it is already on.
 *
 * `level` is normalised to `0 < level <= 1` and mapped to the device's own range: `1` is the
 * brightest the torch can currently go and small values the dimmest. Devices only have a limited
 * number of steps, so {@link getLevel} can return a slightly different value afterwards.
 *
 * Rejects if `level` is out of range, if the level can't be controlled (see
 * {@link isLevelSupported}) and in the same cases as {@link enable}.
 *
 * On Android, turning the torch off resets its level, so {@link enable} and {@link toggle} turn
 * it back on at the device's default level.
 *
 * @example
 * ```typescript
 * import { isLevelSupported, setLevel } from '@tauri-community/tauri-plugin-torch-api'
 * if (await isLevelSupported()) {
 *   await setLevel(0.25)
 * }
 * ```
 */
export async function setLevel(level: number): Promise<void> {
    await invoke("plugin:torch|set_level", { level });
}

/**
 * The torch level: in `0 < level <= 1` while the torch is on, `0` while it is off, and `null`
 * when the level can't be controlled (see {@link isLevelSupported}).
 *
 * @example
 * ```typescript
 * import { getLevel } from '@tauri-community/tauri-plugin-torch-api'
 * const level = await getLevel()
 * ```
 */
export async function getLevel(): Promise<number | null> {
    return await invoke<{ level: number | null }>(
        "plugin:torch|get_level",
    ).then((r) => r.level ?? null);
}

/**
 * Whether the torch level can be controlled with {@link setLevel}.
 *
 * - iOS: on every device with a torch.
 * - Android: on Android 13 (API 33) or newer, with a flash unit that has more than one strength
 *   level. During a barcode scan it depends on the scanner's camera instead, so check again
 *   after a scan starts or ends.
 * - Desktop: never.
 *
 * @example
 * ```typescript
 * import { isLevelSupported } from '@tauri-community/tauri-plugin-torch-api'
 * slider.disabled = !(await isLevelSupported())
 * ```
 */
export async function isLevelSupported(): Promise<boolean> {
    return await invoke<{ supported: boolean }>(
        "plugin:torch|is_level_supported",
    ).then((r) => r.supported);
}
