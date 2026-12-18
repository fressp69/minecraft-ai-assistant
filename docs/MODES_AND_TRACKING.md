# Ultron modes and tracking scope

`/ultron aware` selects feature commands. This is the default for new and existing configs without a mode. `/ultron casual` selects conversation, jokes and explanations. `/ultron` reports the active mode. Selection is saved in `config/smpassistant.json` and survives restarting Minecraft.

The mode applies to voice input, the Prompt tab, the Overview request field and `/assistant REQUEST`. Directly operated GUI controls and existing manual `/track` commands remain available. Switching modes does not turn off existing tracking/hazard settings. It clears pending confirmations/search offers and ignores old model responses, so a delayed response cannot execute after the switch.

- **Aware:** exact feature requests run deterministically. Other feature phrasing uses the bounded command interpreter, never the conversation model. Jokes, greetings and knowledge questions receive no conversational reply. Ignored voice input is silently acknowledged so microphone input can resume.
- **Casual:** feature-shaped requests receive a mode reminder. Chat model commands and locator offers are discarded in both Python and Java, including when an older companion is running. Verified recipe answers remain available as conversation. The model cannot change game features through this path.

## Tracking examples

| Request in aware mode | Behavior |
| --- | --- |
| `find the nearest villagers` | Track currently loaded villager entities; no seed or AI model needed. |
| `locate natural block minecraft:villager` | Correct the wrong type using Minecraft's entity registry, then use loaded entity tracking. |
| `track diamond ore in my render distance` | Search loaded chunks within the configured render distance only; never start a seed search. |
| `find diamond ore within my view distance` | Same loaded-only scope. `near me`, `around me` and explicit loaded-block scope also restrict it. |
| `track diamond ore` | Enable loaded-block tracking and also attempt the existing natural-generation predictor. |
| `locate natural block diamond ore` | Include loaded tracking plus natural prediction, unless render-distance-only scope is stated. |
| `highlight block diamond ore` | Without a scope restriction, enable loaded tracking plus natural prediction. The loaded-block GUI button explicitly requests loaded-only scope. |
| `track TNT` | Ask whether the block or primed TNT entity is meant; both registry types exist. |

Targets are checked against the actual entity/block registries before any seed request. Known plural names are resolved against the registries rather than guessed. Unknown names are rejected. Entities can only be tracked while actually loaded and non-invisible; this is not a global entity locator. Loaded block results use the existing bounded scanner and update over time as chunks load/unload.

Natural-block results remain predictions and retain the existing requirements: a manually supplied world seed, local companion, exact-version vanilla prediction setup and required user EULA acceptance. If the seed is absent, loaded-block tracking stays active and only the natural search is skipped. Unavailable prediction services do not disable loaded tracking. Server/world settings can make natural predictions differ from actual terrain.

The updated scripts export into `config/smpassistant-companion-v11`, preserving earlier edited exports. Stop the old companion before starting the new one. Fabric 1.21.11, Java 21 and existing per-SMP opt-in permissions remain unchanged.


## Short recipes and feature phrases

In casual mode, “How do I craft a grindstone?” replies: “It's 2 sticks, 1 stone slab, and 2 wooden planks.” Repeated ingredients are totaled, alternatives mean either ingredient, and recipes never display a grid. Batch recipes also state how many items they make.

In aware mode, these phrases activate the same existing player toggle immediately, without an Ollama request:
- “Hey Ultron, highlight surrounding players.”
- “Show nearby players.”
- “Turn on player highlighting.”
- “Activate player outlines.”

“Turn off player highlighting” or “stop highlighting surrounding players” disables it. “Show nearby monsters” enables hostile-mob highlighting. “Enable hazard warnings” and “turn off hazard detection” control hazards. Prefixes such as “could you please” are supported. “Show players” still lists online players.

This is intent recognition with explicit phrase aliases, inspired by the requested Jarvis-style behavior; no Jarvis source was supplied or copied. Text and voice share `intent-aliases.json`. Full phrases must match; embedded mentions in questions or jokes are not aliases. Aware mode remains the saved default and casual mode cannot execute these phrases. All existing per-server permissions still apply.

Urgency and courtesy words are accepted at the edges of feature requests: “highlight surrounding players quick!”, “quickly show nearby players please”, and “turn off player highlighting now”. They do not remove negation, additional actions, or the “quick drop” banter guard. Generic registry searches also accept trailing urgency words.

“Track nearby entities and players quick” and “highlight nearby entities” activate loaded-entity highlighting, including players, within render distance. This includes non-player entities such as mobs and dropped items, subject to the existing visibility checks and nearest-256 target limit. No seed or model is needed. “Hide entities and players” or “stop entity tracking” clears all entity/player tracking; “hide players” can turn off the player part separately. Switching worlds and “stop tracking” also clear this group. Casual mode continues to reject these actions.
