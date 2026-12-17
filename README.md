# Minecraft AI Assistant

Use `/ultron aware` for feature commands (default) or `/ultron casual` for conversation. Selection persists across restarts. Entity/block types and loaded-only tracking scope are resolved deterministically; see [modes and tracking](docs/MODES_AND_TRACKING.md).
Fresh Fabric 1.21.11 client-only project. No JARVIS code, injection, combat automation, ShadowJar, or Kotlin Gradle scripts.

Development milestone; not a production release. Use only on worlds and SMPs where client-side assistance is permitted. All active tracking is opt-in. No seed cracking or anti-cheat bypass. The locator requires a manually supplied seed and compatible generation settings.

Build: Java 21, Gradle 9.5.1, `gradle clean build`. GitHub Actions publishes the remapped standalone development JAR after checks. Install Fabric API separately.

References: TileFinder (MIT), loaded chunk/block-entity scanning approach; SeedFinder (MIT), Java structure API; OpenUltron (Apache-2.0), local voice/instant command/streaming response design. No upstream source copied at this milestone.

See [development status and setup](docs/STATUS.md). Press J to open the standalone nine-tab screen; O stops current tracking. Fabric API is required. The optional Python companion source is included inside the mod JAR and can be extracted using the Voice tab's Export companion files button. It is not a bundled Python runtime or executable. It is required for microphone/TTS and optional vanilla prediction; SeedFinder is also a separate optional local service.

## Protocol / Ultron presentation
Approved Kingdoms-inspired 640x360 atlas implemented with independent custom controls, 300ms pop-in, 220ms pop-out, 200ms tab fade-out then 180ms fade-in, native local Minecraft sound events, and a bottom-left status panel. Subtitles use the vanilla local action bar with one code point per tick and native final fade. Export updated companion scripts to `config/smpassistant-companion-v10`; both Protocol and Ultron are default wake words.

## Prompt conversation
Open J → Prompt and type a question, then ENTER. Chat replies and confirmations are client-only. General conversation requires a configured model; optional Minecraft Wiki links are suggested article titles, not live lookups. See docs/VOICE.md for the v10 companion and text-only mode.

Voice includes model selection, connection testing, and owned companion start/stop controls. Text mode requires Python without voice packages. See [Ollama setup](docs/OLLAMA.md) and [voice setup](docs/VOICE.md).

Local Ollama with qwen2.5:3b is the default for new configs. Recipe answers use verified vanilla 1.21.11 data before inference. See [local Ollama setup](docs/LOCAL_OLLAMA.md). Existing cloud backend choices are preserved.
