<style>
.logo.vite:hover {
    filter: drop-shadow(0 0 2em #747bff);
}

.logo.svelte:hover {
    filter: drop-shadow(0 0 2em #ff3e00);
}

.level {
    display: flex;
    flex-direction: column;
    align-items: center;
    gap: 0.5em;
    margin: 1em 0;
}

.level input[type="range"] {
    width: min(20em, 80vw);
    padding: 0;
    box-shadow: none;
}

.level .note {
    margin: 0;
    font-size: 0.9em;
    opacity: 0.7;
}
</style>

<script>
import {
    disable,
    enable,
    getLevel,
    isAvailable,
    isEnabled,
    isLevelSupported,
    setLevel,
    toggle,
} from "@tauri-community/tauri-plugin-torch-api";
import { onMount } from "svelte";
import Greet from "./lib/Greet.svelte";

let response = "";

let levelSupported = null;
let level = 1;

let levelBusy = false;
let pendingLevel = null;

onMount(refreshLevelSupport);

function updateResponse(returnValue) {
    response += `[${new Date().toLocaleTimeString()}] ${
        typeof returnValue === "string"
            ? returnValue
            : JSON.stringify(returnValue)
    }\n`;
}

async function toggleTorch() {
    toggle()
        .then((on) => updateResponse(on ? "Torch is on" : "Torch is off"))
        .catch(updateResponse);
}

async function onTorch() {
    enable()
        .then(() => updateResponse("Torch is on"))
        .catch(updateResponse);
}

async function offTorch() {
    disable()
        .then(() => updateResponse("Torch is off"))
        .catch(updateResponse);
}

async function checkTorch() {
    Promise.all([isAvailable(), isEnabled(), isLevelSupported(), getLevel()])
        .then(([available, enabled, levelSupported, level]) =>
            updateResponse({ available, enabled, levelSupported, level }),
        )
        .catch(updateResponse);
    refreshLevelSupport();
}

async function refreshLevelSupport() {
    try {
        levelSupported = await isLevelSupported();
        const current = await getLevel();
        if (current) {
            level = current;
        }
    } catch (e) {
        levelSupported = false;
        updateResponse(e);
    }
}

async function applyLevel(value) {
    pendingLevel = value;
    if (levelBusy) {
        return;
    }
    levelBusy = true;
    while (pendingLevel !== null) {
        const next = pendingLevel;
        pendingLevel = null;
        try {
            await setLevel(next);
        } catch (e) {
            updateResponse(e);
        }
    }
    levelBusy = false;
}

async function logLevel() {
    while (levelBusy) {
        await new Promise((resolve) => setTimeout(resolve, 50));
    }
    getLevel()
        .then((actual) =>
            updateResponse(`Level set to ${level}, device reports ${actual}`),
        )
        .catch(updateResponse);
}

async function onTorchAtLevel() {
    enable({ level })
        .then(() => updateResponse(`Torch is on at level ${level}`))
        .catch(updateResponse);
}
</script>

<main class="container">
    <button onclick={onTorch}> Turn On Torch </button>
    <button onclick={offTorch}> Turn Off Torch </button>
    <button onclick={toggleTorch}> Toggle Torch </button>
    <button onclick={checkTorch}> Check Torch </button>

    <div class="level">
        <label for="torch-level">
            Torch level: {Math.round(level * 100)}%
        </label>
        <input
            id="torch-level"
            type="range"
            min="0.01"
            max="1"
            step="0.01"
            bind:value={level}
            disabled={!levelSupported}
            oninput={(e) => applyLevel(Number(e.currentTarget.value))}
            onchange={logLevel}
        />
        <button onclick={onTorchAtLevel} disabled={!levelSupported}>
            Turn On At Level
        </button>
        {#if levelSupported === false}
            <p class="note">
                Torch level control is not supported on this device. Android
                needs Android 13 or newer and a flash unit with adjustable
                strength; desktop has no torch.
            </p>
        {/if}
    </div>
    <pre>{response}</pre>
    <h1>Welcome to Tauri!</h1>

    <div class="row">
        <a href="https://vite.dev" target="_blank">
            <img src="/vite.svg" class="logo vite" alt="Vite Logo" />
        </a>
        <a href="https://tauri.app" target="_blank">
            <img src="/tauri.svg" class="logo tauri" alt="Tauri Logo" />
        </a>
        <a href="https://svelte.dev" target="_blank">
            <img src="/svelte.svg" class="logo svelte" alt="Svelte Logo" />
        </a>
    </div>

    <p>Click on the Tauri, Vite, and Svelte logos to learn more.</p>

    <div class="row">
        <Greet />
    </div>
</main>
