# Ollama setup for Protocol / Ultron

## Start

Install Fabric Loader, Fabric API and this mod for Minecraft 1.21.11. Enable Local companion in J → Voice, export files, then copy the launch command and paste it into PowerShell. The launcher reads the existing local token from the Minecraft config. It never prints or stores a new token. Select a model and text or voice. Keep the terminal open.

Python 3 is required. Text mode uses the standard library. For voice, create a virtual environment in the exported companion folder and install its requirements only if desired. Run the launcher with that environment's Python executable. Voice setup may download Whisper weights on first use. Offline TTS uses pyttsx3. Existing v3 files and settings are left untouched. Export to v4 to get the updated scripts.

## Ollama

Check `ollama --version` and `Invoke-RestMethod http://127.0.0.1:11434/api/version`. Install only if missing, using the official Windows installer at https://docs.ollama.com/windows or the documented command `irm https://ollama.com/install.ps1 | iex` if available. Start the Ollama Windows app if its API is offline. Pull a model explicitly with `ollama pull qwen3:4b` for a small local trial. For cloud, run `ollama signin` yourself and use an available cloud model such as `gemma4:31b-cloud`. Cloud requests send prompts and recent history to Ollama and incur usage charges. Direct API access requires a key from https://ollama.com/settings/keys and is not configured by this launcher.

## Model choices

- qwen3:4b is a starting point for local trials. It supports tools and the companion disables thinking for this model family to reduce latency. Memory use includes context and runtime overhead. Test with Minecraft open.
- qwen3:8b may improve conversation at a higher memory cost. Use it only if GPU and system memory have headroom.
- gemma4:31b-cloud is a candidate when local inference competes with Minecraft. Quality and latency depend on network and service load. Ollama lists per-million-token prices and current limits at https://ollama.com/pricing. Cloud structured outputs are currently unsupported, so the companion validates JSON locally.
- Existing OmniRoute configurations remain available through assistant.py. Their privacy and costs depend on the configured provider.

These are candidates, unbenchmarked on your computer. No model can determine live coordinates or identities. Java resolves player identities and performs deterministic searches under the existing server permissions.

## Diagnostics

Run the exported launcher with `--doctor` to check Python modules and the local API. Run it with `--benchmark` to measure six model responses and JSON parsing, then inspect Ollama resident memory. This makes real requests to the selected model, including cloud billing when applicable. It does not execute commands. Review answers manually for correctness. The probe does not measure Minecraft FPS or end-to-end speech latency.

Run `scripts/inspect-hardware.ps1` in PowerShell with Minecraft open, then again without the model and with the model loaded. Compare free RAM, GPU memory and Java working set. Observe Minecraft's F3 frame times in the same scene for a meaningful performance comparison. NVIDIA telemetry is available when nvidia-smi is installed. For other GPUs use Task Manager's dedicated GPU memory display and compare GPU usage. Driver compatibility is documented at https://docs.ollama.com/gpu.

## Limits

The companion keeps up to 12 recent turns in model requests and resets history when the world changes. Local Ollama uses a 4096-token context and schema-constrained JSON. Cloud and OmniRoute responses are parsed and checked locally. The Java bridge remains responsible for permission checks and world data. Replies currently complete before speech begins, with sentence-chunk playback. No credentials belong in source control.
