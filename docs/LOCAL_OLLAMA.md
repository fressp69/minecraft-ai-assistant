# Local Ollama 3B setup

New configs default to `ollama` / `qwen2.5:3b`. Existing provider choices are preserved; change them in J -> Voice when switching. No cloud account or API key is needed for this local model.

1. Install Ollama for Windows from https://ollama.com/download. The documented PowerShell installer is `irm https://ollama.com/install.ps1 | iex`; the official signed Windows installer can also be run directly.
2. Open Ollama and pull `qwen2.5:3b` (about 1.9 GB Q4_K_M weights). This is a trial on the GTX 1650 4 GB laptop, not a guarantee of smooth simultaneous gameplay.
3. Install the latest Fabric 1.21.11 JAR and Fabric API. Restart Minecraft after replacing the mod.
4. J -> Voice -> enable Local companion, select Ollama, enter `qwen2.5:3b`, then Start companion. Text chat needs Python only. Exported v6 files preserve previous v5 edits. Stop an old companion before starting v6 on port 8766.
5. Refresh models and Test connection, then ask a question in Prompt. Actual microphone/TTS still needs the explicit packages in VOICE.md.

The existing local profile caps context at 4096, uses two CPU threads, a 60-second residency and bounded output. Requests use an enforced JSON schema. There is no automatic cloud fallback. Model residency can be inspected with `ollama ps`; use `ollama stop qwen2.5:3b` to release it. Starting a local model alongside Minecraft may require closing other memory-heavy applications; the setup never closes them automatically.

## Recipe accuracy

Crafting questions use `recipes-1.21.11.json` before inference. Its 1,470 source recipes were extracted from the official Java 1.21.11 client after its SHA-1 matched Mojang's published `ba2df812c2d12e0219c489c4cd9a5e1f0760f5bd`. The index records the official version-metadata URL. Run `tools/extract_recipes.py PATH_TO_OFFICIAL_CLIENT_JAR` to reproduce it.

Supported shaped, shapeless, furnace/blast-furnace/smoker/campfire, stonecutter and smithing-transform recipes are formatted from that data. Ingredient tags remain visible as “Any …” choices; they are not guessed by the model. Unsupported or unrecognized recipe requests ask for an exact item instead of fabricating ingredients. Special dynamic recipes and server datapack changes are not fully represented. A general question that reaches the model remains model-generated.

Examples: grindstone uses sticks/stone slab/sticks above planks/empty/planks; piston uses planks above cobblestone/iron/cobblestone and cobblestone/redstone/cobblestone. The current shield recipe references the vanilla `wooden_tool_materials` tag, which resolves to planks in 1.21.11. Tests cover these differences and render every indexed result.

Vanilla recipe data remains Mojang/Microsoft game data; the project's source-code license does not relicense the assets. No game executable or player save data is bundled.
