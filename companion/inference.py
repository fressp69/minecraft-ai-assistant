"""Bounded Ollama transport. Cloud is selected explicitly by its :*-cloud tag."""
import json
import urllib.error
import urllib.request

BASE = "http://127.0.0.1:11434"
LIMIT = 131072

class InferenceError(Exception):
    pass

def request(url, payload=None, timeout=30):
    data = None if payload is None else json.dumps(payload).encode()
    req = urllib.request.Request(url, data=data, headers={"Content-Type": "application/json"})
    try:
        with urllib.request.urlopen(req, timeout=timeout) as response:
            raw = response.read(LIMIT + 1)
        if len(raw) > LIMIT:
            raise InferenceError("Model response exceeded the size limit.")
        return json.loads(raw)
    except urllib.error.HTTPError as exc:
        messages = {401: "Run ollama signin yourself to use cloud models.",
                    403: "Cloud access denied. Check your Ollama account.",
                    404: "Model unavailable. Refresh models or pull the selected local model.",
                    429: "Cloud usage limit reached. Check your Ollama balance."}
        raise InferenceError(messages.get(exc.code, "Model service returned HTTP " + str(exc.code) + ".")) from None
    except (OSError, ValueError) as exc:
        raise InferenceError("Model connection failed or timed out. Check Ollama and the selected model.") from None

def models():
    obj = request(BASE + "/api/tags", timeout=3)
    return sorted({m["name"] for m in obj.get("models", [])
                   if isinstance(m, dict) and isinstance(m.get("name"), str)})

def chat(messages, backend, model, schema=None, temperature=.4, tokens=650):
    if backend == "ollama":
        cloud = model.endswith("-cloud") or model.endswith(":cloud")
        payload = {"model": model, "messages": messages, "stream": False,
                   "options": {"temperature": temperature, "num_predict": tokens}}
        if not cloud:
            payload.update({"format": schema or "json", "keep_alive": "60s"})
            payload["options"].update({"num_ctx": 4096, "num_thread": 2})
        # These families support disabling reasoning to reduce voice latency.
        if model.split(":")[0] in ("qwen3", "qwen3.5", "gemma4"):
            payload["think"] = False
        obj = request(BASE + "/api/chat", payload)
        if obj.get("done_reason") == "length":
            raise InferenceError("Model reply was truncated. Try a shorter question.")
        return obj["message"]["content"]
    if backend == "omniroute":
        obj = request("http://127.0.0.1:20128/v1/chat/completions",
                      {"model": model, "messages": messages, "temperature": temperature,
                       "max_tokens": tokens, "stream": False})
        return obj["choices"][0]["message"]["content"]
    raise InferenceError("Select Ollama or OmniRoute and a model.")
