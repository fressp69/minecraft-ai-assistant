# Nemotron through OmniRoute

Ollama is optional and is not used by this route. The path is Protocol -> local Python companion -> local OmniRoute -> NVIDIA API. Microphone recognition remains local; typed requests and recent conversation history go to NVIDIA for inference.

## Where to enter the NVIDIA key

1. Open http://127.0.0.1:20128/dashboard/providers.
2. Complete OmniRoute's first-run dashboard password setup yourself if prompted.
3. Choose **NVIDIA NIM**, then **Add connection** / **Add API Key**.
4. Enter your **NVIDIA API key** in that provider's **API Key** field and save it. The provider base URL is `https://integrate.api.nvidia.com/v1`.
5. Refresh/import the provider model catalog and select `nvidia/nemotron-3.5-lightning-30b-a3b`.

Create or manage your NVIDIA key yourself at https://build.nvidia.com/settings. Do not put the NVIDIA key in Minecraft's companion token field or in a Git-tracked file.

## Separate OmniRoute client key

Current OmniRoute authenticates clients with its own key. In **Dashboard -> API Keys**, create an OmniRoute key yourself and allow access to the NVIDIA connection. Save only that OmniRoute key, on one line without quotes, in:

`config/smpassistant-companion-v5/omniroute-key.txt`

This is beside the exported `assistant.py`. The file is never exported, overwritten, logged or bundled by the mod. It is a local plaintext secret; protect it like the existing companion token. Alternatively provide `OMNIROUTE_API_KEY` to the companion process environment. The environment takes precedence. This client key is distinct from both the NVIDIA provider key and Minecraft's bridge token. Missing or rejected keys produce setup instructions; authentication is never disabled.

## Minecraft

- Install the updated Fabric 1.21.11 JAR with Fabric API, then restart Minecraft.
- J -> Voice -> enable Local companion. New configs default to OmniRoute and `nvidia/nvidia/nemotron-3.5-lightning-30b-a3b`; existing backend/model choices are preserved.
- For an existing config, select OmniRoute and enter that full route ID in the model field. The doubled `nvidia/` is intentional: provider prefix followed by NVIDIA's upstream model ID.
- Start companion (text mode needs only Python). Save its OmniRoute client key as above.
- Refresh models uses the companion to query OmniRoute with the client key. Test connection checks the bridge; a Prompt question tests inference.
- Microphone/TTS uses the existing explicit dependency setup in VOICE.md. Protocol and Ultron wake words, deterministic locators, roster checks and confirmations remain intact.

Nemotron Lightning requests disable thinking and request a strict JSON schema to reduce latency and improve response reliability. Replies still undergo the existing action/type validation. No local model weights are loaded, no paid fallback is configured, and no real NVIDIA inference is verified until you enter the keys and test a request. NVIDIA's free endpoint has account/provider limits and is not an unlimited availability promise.

Existing v4 exports are preserved; v5 avoids replacing edited scripts. Stop any old companion before starting v5 on port 8766.

References: https://build.nvidia.com/nvidia/nemotron-3.5-lightning-30b-a3b and https://github.com/cheaper-inference/OmniRoute/wiki/User-Guide.
