# Ollama for Protocol / Ultron

Research checked 2026-12-16 against official Ollama documentation and model tags. Availability, prices and limits can change.

## Measured machine and recommendation

The physical Windows 11 Pro ILLEGEAR RAVEN SE laptop reports an Intel i7-10750H (6 cores/12 threads), GTX 1650 (4096 MiB dedicated VRAM, driver 596.21), Intel UHD graphics, and 15.84 GiB RAM. Minecraft javaw was running at about 3.4 GiB resident memory. Initial free physical RAM was only 0.34 GiB. GPU snapshot: 991 MiB used and 49% utilization; this is a point-in-time reading, not a gameplay benchmark. C: had 14.5 GiB free; D: had 413.7 GiB free. Python 3.14.3 exists. Ollama was initially absent and its local API did not respond.

The NVIDIA hardware/driver meets Ollama's documented CUDA requirements, but actual GPU acceleration is unverified until a local model loads and `/api/ps` / `ollama ps` reports GPU residency. An installed driver alone is not an acceleration test. Available VRAM (~3 GiB at the snapshot) must also accommodate Minecraft rendering and model context/runtime buffers. Almost no system RAM headroom makes local inference a poor current default. No FPS, frame-time or thermal performance claim has been measured.

Recommended architecture: existing deterministic mod commands plus an explicitly selected Ollama Cloud conversation model. Start with `gpt-oss:20b-cloud` for cost/latency evaluation; compare `gemma4:cloud` for conversational style and Minecraft answers after signing in. This is a provisional hardware-aware recommendation, not a measured winner. Neither has been benchmarked on this account. Keep heavier reasoning models optional for complex questions. Exact commands already bypass inference, so a second resident command model provides little benefit here.

| Candidate | Resources | Use-case assessment |
| --- | --- | --- |
| gpt-oss:20b-cloud | No local model weights; network/account required | First conversation trial: tool-capable family; JSON must be validated in the companion. |
| gemma4:cloud | No local weights; network/account required | Alternative for personality and explanations; test recipes, slang and latency against the same prompts. |
| gpt-oss:120b-cloud | No local weights; potentially longer generation | Optional difficult explanations; quality/latency gains unmeasured. |
| qwen3.5:2b-q4_K_M | About 1.9 GB on disk; runtime memory higher | Preferred local trial after freeing RAM, with 4096 context and thinking off. Detailed mechanics and personality reliability unmeasured. |
| qwen3.5:0.8b | Default tag about 1.2–1.3 GB on disk | Smaller language-understanding fallback; expected factual limitations, unmeasured. |
| qwen3.5:4b / gemma4:e2b | Default tags about 3.3–4.0 / 4.6–7.5 GB on disk | Insufficient GPU/system headroom alongside the current game session. |
| gpt-oss:20b local | About 14 GB on disk plus runtime | Unsuitable alongside Minecraft on this 16 GB machine. |

Disk sizes are published download sizes, not measured peak memory. Minecraft knowledge, JSON reliability, instruction following, SMP slang, personality consistency and voice latency require a real authenticated trial. Recent history is bounded; advertised large context windows are deliberately not used locally because of their memory cost.

## Installation and authentication

The requested official Windows installation command is:

```powershell
irm https://ollama.com/install.ps1 | iex
```

Do not reinstall a working installation. After completion verify `ollama --version`, `Invoke-RestMethod http://127.0.0.1:11434/api/version`, and `/api/tags`. The installer and local model downloads need several GB. The mod does not change environment variables or move model files. For future local models, consider a new model directory on D: using the documented OLLAMA_MODELS setting, preserving any existing setting/files.

For cloud access run this yourself:

```cmd
ollama signin
```

No login or credentials are handled by the mod. The local Ollama service forwards explicitly selected cloud models using your Ollama login. Direct HTTPS cloud access is not needed here. If you separately choose direct API access, create your own key at https://ollama.com/settings/keys and keep it out of Git and companion tokens.

The current pricing page lists pay-as-you-go cloud usage with no subscription and 3 concurrent requests; the $0 plan price does not mean inference is free. Prices per million tokens: gpt-oss:20b $0.07 input / $0.30 output; gemma4 $0.14 / $0.40; gpt-oss:120b $0.15 / $0.60. Pro is $20 monthly (or $200 annually) with $60 monthly usage credits; Max is $100 monthly with $300 credits and 10 concurrent requests. Account eligibility, available balance, model access and rate limits must be checked in your own account. No subscription or credits were purchased. The companion handles HTTP 401/403/404/429 without switching providers or automatic retries.

## Verification

Run `py -m unittest discover -s companion -v` for transport, response validation, real loopback HTTP authentication, and existing locator/voice/router regressions. Fixture model calls test code behavior, not real model quality. GitHub Actions builds/tests Java 21 and Fabric 1.21.11 and publishes a remapped JAR directly as a prerelease asset for main or an explicitly dispatched build.

After installing Ollama and signing in, test:

- Ultron, how does an iron farm work? Check Java villagers, sleep/panic and spawning requirements. Offline fallback covers a basic explanation.
- How do I craft a grindstone? Check the full grid: stick/stone slab/stick; plank/empty/plank; empty/empty/empty.
- Do you think Z4 would quick drop? Hypothetical banter, no invented skill/live player observation or game action.
- Locate the nearest ancient city. Deterministic `locate structure ancient city`; existing seed, permissions and locator prerequisites apply. No LLM coordinates.
- Add Z4 to our allies list. Existing online roster matching and ambiguity confirmation handle identities.
- What about a cherry grove? After the structure request, a recognized biome changes the search category to biome. Without a prior search this is conversation and may offer a confirmed search.

Measure time to completed validated response and first audible speech separately: five warm trials per model plus a cold start. Record `/api/ps` memory, NVIDIA VRAM, free RAM and Minecraft frame times in the same world/settings. Do not infer FPS impact from token throughput. Stop the local model with `ollama stop MODEL` if rendering stutters. Deterministic/offline timings and mocked JSON tests are not model latency/reliability benchmarks.

## Sources

- https://docs.ollama.com/llms.txt
- https://docs.ollama.com/quickstart.md
- https://docs.ollama.com/cloud.md
- https://docs.ollama.com/gpu.md
- https://docs.ollama.com/windows.md
- https://docs.ollama.com/api/introduction.md
- https://docs.ollama.com/api/openai-compatibility.md
- https://docs.ollama.com/api/chat.md
- https://docs.ollama.com/capabilities/structured-outputs.md (cloud schemas currently unsupported)
- https://ollama.com/library/qwen3.5/tags
- https://ollama.com/library/gemma4
- https://ollama.com/library/gpt-oss
- https://ollama.com/pricing

The existing design was reviewed against the referenced OpenUltron repository. No upstream source or desktop control tools were imported.
