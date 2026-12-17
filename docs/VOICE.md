# Voice companion

Use `/ultron casual` for conversation and jokes, or `/ultron aware` for feature requests. Aware is the default; your selection is saved across restarts. See [mode and tracking behavior](MODES_AND_TRACKING.md). Casual model replies cannot change game features.

Local Ollama with qwen2.5:3b is the default for new configurations. See [local setup and verified recipe answers](LOCAL_OLLAMA.md). Existing backend choices are preserved.

## Start from the Voice tab (v10)

1. Install the mod and Fabric API. Python must already be installed; the mod never installs external software.
2. J -> Voice -> enable Local companion. Leave Microphone / speech off for text chat, which needs only Python's standard library.
3. Open Ollama, then Refresh models and Next model, or type an exact model tag. Switch backend selects Ollama or the existing OmniRoute endpoint. OmniRoute model discovery uses the authenticated running companion.
4. Start companion saves the model, exports missing v10 scripts and passes the existing config path to Python. No token copying is needed; the token stays in the config rather than process arguments. Test connection checks bridge health. Send a Prompt question to test actual inference.
5. Use Prompt to type, or enable Microphone / speech after explicit voice setup below. Stop and Start after changing model, backend or microphone mode.

Stop terminates only a process started by this mod. The owned process stops when Minecraft exits. A manually started companion is never replaced or stopped. If port 8766 is occupied, stop the old companion yourself first.

An Ollama cloud tag sends your prompt and up to 12 recent turns to Ollama. For that optional backend, sign in yourself using `ollama signin`. No automatic sign-in, key creation, subscription or cloud fallback occurs. Local tags keep inference local. Optional Edge TTS has its own online privacy behavior.

The launcher uses an exported `.venv` if present, otherwise `py` on Windows or `python3` elsewhere. Startup failures appear in `config/smpassistant-companion-v10/companion.log`. Export / guide preserves existing files. Older v2/v3/v4/v5 exports are retained separately.

### Explicit voice setup

Open PowerShell in the exported `config/smpassistant-companion-v10` folder:

```powershell
py -m venv .venv
.\.venv\Scripts\python.exe -m pip install -r requirements.txt
```

Packages install only when you run these commands. If your Python version has no compatible native wheels, use a supported Python 3.11/3.12 installation for the venv. Do not reinstall working dependencies. First microphone startup downloads Whisper tiny.en/base.en weights. Speaker verification and Edge TTS remain optional. Edge playback also needs an existing ffplay installation and the manual `--edge-tts` option; the GUI uses offline TTS.

### Manual startup

```powershell
py assistant.py --text-only --check --backend ollama --model qwen3.5:2b-q4_K_M
py assistant.py --text-only --config ..\smpassistant.json --backend ollama --model gpt-oss:20b-cloud
```

Omit `--text-only` for microphone/TTS after package setup. Existing `SMP_ASSISTANT_TOKEN` launch methods still work. Never publish the config, tokens, speaker profiles, private conversation logs or API keys.

### Inference behavior

Ollama uses native `/api/chat`. Local requests enforce a JSON schema, a 4096-token context, two CPU threads, 650 output tokens and a 60-second residency. Supported Qwen/Gemma families disable thinking for latency. Cloud requests omit unsupported schema controls and still undergo type/action validation. OmniRoute keeps its existing OpenAI-compatible endpoint. Conversation requests are serialized; no automatic retry or second model doubles cloud costs.

The bridge returns complete validated JSON before executing a command or speaking. Partial JSON cannot safely be executed or spoken, so token streaming would not reduce this contract's time to first speech. Existing sentence-by-sentence TTS remains intact. Common explicit ancient-city/cherry-grove requests bypass inference. Actual player identities and locator results remain in deterministic mod systems; apparent generated coordinate/result claims are suppressed. This does not prove immunity to every natural-language hallucination; general explanations are model-generated.

See [Ollama model selection and verification](OLLAMA.md).

## Existing optional features
Optional local speaker verification uses a separately obtained WeSpeaker VoxCeleb ResNet34 ONNX model (see OpenUltron's voice_id.py and its WeSpeaker model notice; model is not distributed here). Use `--speaker-model /path/to/model.onnx --enroll-voice` once, then launch with the same model and profile without --enroll-voice. The profile is stored locally. A missing or malformed configured profile prevents startup; failures and short clips are rejected when verification is enabled. This is a convenience filter, not authentication or replay protection. The default without a model is no speaker filtering.

The companion accepts follow-up speech after username ambiguity prompts; the actual pending candidate list stays in Java and expires. Sentence-chunk TTS is available; online playback can be interrupted using Stop speech, while offline SAPI/pyttsx3 stops between sentences. Local wake/STT may download model weights at first setup. Optional Edge TTS sends response text to its service. Microphone and actual device behavior have not been tested.

Default wake words: Protocol or Ultron. Override with --wake "Protocol" or --wake "Protocol|Ultron". Re-export the updated scripts using the Voice tab; this version uses config/smpassistant-companion-v10 to avoid silently overwriting earlier edited files.

## Prompt
Export v10 scripts. Start assistant.py --text-only --backend ollama --model YOUR_MODEL for text without a microphone, or omit --text-only for voice. OmniRoute may send prompts and recent history to its configured provider. General answers are model-generated. Supported recipes use the bundled vanilla 1.21.11 index and short ingredient totals; server datapack changes are not reflected. The basic iron farm explanation is also available offline. Optional wiki article links appear in local Minecraft chat. Locator offers require yes/no and SMP permission. History is bounded and resets on world changes.
