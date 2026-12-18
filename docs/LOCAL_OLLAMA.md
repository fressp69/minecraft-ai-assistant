# Local Ollama 3B setup

New configs default to `ollama` / `qwen2.5:3b`. Existing provider choices are preserved; change them in J -> Voice when switching. No cloud account or API key is needed for this local model.

1. Install Ollama for Windows from https://ollama.com/download. The documented PowerShell installer is `irm https://ollama.com/install.ps1 | iex`; the official signed Windows installer can also be run directly.
2. Open Ollama and pull `qwen2.5:3b` (about 1.9 GB Q4_K_M weights). This is a trial on the GTX 1650 4 GB laptop, not a guarantee of smooth simultaneous gameplay.
3. Install the latest Fabric 1.21.11 JAR and Fabric API. Restart Minecraft after replacing the mod.
4. J -> Voice -> enable Local companion, select Ollama, enter `qwen2.5:3b`, then Start companion. Text chat needs Python only. Exported v11 files preserve earlier exports. Stop an old companion before starting v11 on port 8766.
5. Refresh models and Test connection, select `/ultron casual`, then ask a question in Prompt to test conversation. Use `/ultron aware` for feature commands (the default mode). Your mode is saved across restarts. Actual microphone/TTS still needs the explicit packages in VOICE.md.

The existing local profile caps context at 4096, uses two CPU threads, a 60-second residency and bounded output. Requests use an enforced JSON schema. There is no automatic cloud fallback. Model residency can be inspected with `ollama ps`; use `ollama stop qwen2.5:3b` to release it. Starting a local model alongside Minecraft may require closing other memory-heavy applications; the setup never closes them automatically.

## Recipe accuracy

Crafting questions use `recipes-1.21.11.json` before inference. Its 1,470 source recipes were extracted from the official Java 1.21.11 client after its SHA-1 matched Mojang's published `ba2df812c2d12e0219c489c4cd9a5e1f0760f5bd`. The index records the official version-metadata URL. Run `tools/extract_recipes.py PATH_TO_OFFICIAL_CLIENT_JAR` to reproduce it.

Supported shaped, shapeless, furnace/blast-furnace/smoker/campfire, stonecutter and smithing-transform recipes are formatted from that data. Replies total the ingredients in one sentence, without a crafting grid. Verified planks tags use “wooden planks”; coal/charcoal and sand/red sand remain alternatives. Other tags retain their names instead of guessing which items qualify. Unsupported or unrecognized recipe requests ask for an exact item instead of fabricating ingredients. Special dynamic recipes and server datapack changes are not fully represented. A general question that reaches the model remains model-generated.

Examples: “It's 2 sticks, 1 stone slab, and 2 wooden planks.” For a piston: “It's 3 wooden planks, 4 cobblestone, 1 iron ingot, and 1 redstone dust.” Batch output counts and non-crafting workstations appear as short extra sentences. The current shield recipe references the vanilla `wooden_tool_materials` tag, which resolves to planks in 1.21.11. Tests cover these differences and render every indexed result.

Vanilla recipe data remains Mojang/Microsoft game data; the project's source-code license does not relicense the assets. No game executable or player save data is bundled.

## Measured laptop trial, 2026-12-16

The official Ollama 0.40.22 Windows installer was signature-verified and installed. CUDA 13 stalled or timed out during the short warm-up test. The installed CUDA 12 runtime completed Qwen's cold load and short reply in 7.8 seconds with Flash Attention disabled. The tested user profile is `OLLAMA_LLM_LIBRARY=cuda_v12`, `OLLAMA_FLASH_ATTENTION=0`, `OLLAMA_NUM_PARALLEL=1`, `OLLAMA_MAX_LOADED_MODELS=1`. No conflicting existing user settings were overwritten.

With Minecraft running, three Qwen 2.5 3B model replies took 6.4–12.3 seconds; three Llama 3.2 3B replies took 5.9–14.4 seconds. Each model produced three valid JSON objects, but both gave incorrect Minecraft explanations. These are six individual trials, not a statistically robust benchmark. Qwen's reported model allocation was about 2.08 GiB, fully in VRAM; Llama reported about 2.89 GiB total with 2.19 GiB in VRAM. Total GPU usage with the game was about 3.2–3.3 GiB. System memory load was 95%; no FPS/frame-time or microphone measurements were made.

Qwen is retained as the lower-resource option. Llama's temporary trial download was removed. Exact recipes bypass both models, and the existing checked basic iron-farm explanation is reused for the basic question; unrelated locator suggestions and irrelevant wiki titles are filtered. General free-form answers remain unverified and should not be treated as an authoritative Minecraft reference.

Basic farm explanation reference: [Minecraft Wiki: iron golem spawning](https://minecraft.wiki/w/Iron_golem).
