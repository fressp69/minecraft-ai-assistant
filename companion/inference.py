"""Bounded Ollama and authenticated OmniRoute transports."""
import json
import os
from pathlib import Path
import urllib.error
import urllib.request

BASE = "http://127.0.0.1:11434"
LIMIT = 131072

class InferenceError(Exception):
    pass

def request(url, payload=None, timeout=30, headers=None):
    data = None if payload is None else json.dumps(payload).encode()
    req = urllib.request.Request(url, data=data, headers={"Content-Type": "application/json", **(headers or {})})
    try:
        with urllib.request.urlopen(req, timeout=timeout) as response:
            raw = response.read(LIMIT + 1)
        if len(raw) > LIMIT:
            raise InferenceError("Model response exceeded the size limit.")
        return json.loads(raw)
    except urllib.error.HTTPError as exc:
        if url.startswith("http://127.0.0.1:20128/"):
            messages = {401: "OmniRoute rejected its client key. Set OMNIROUTE_API_KEY or omniroute-key.txt (not your NVIDIA key).",
                        403: "OmniRoute denied this route. Check the client key's NVIDIA connection access.",
                        404: "OmniRoute model unavailable. Import the NVIDIA model and copy its full route ID.",
                        429: "NVIDIA/OmniRoute usage limit reached. Try again later."}
        else:
            messages = {401: "Run ollama signin yourself to use cloud models.",
                    403: "Cloud access denied. Check your Ollama account.",
                    404: "Model unavailable. Refresh models or pull the selected local model.",
                        429: "Cloud usage limit reached. Check your Ollama balance."}
        message=messages.get(exc.code, "Model service returned HTTP " + str(exc.code) + ".")
        exc.close()
        raise InferenceError(message) from None
    except (OSError, ValueError) as exc:
        raise InferenceError("Model connection failed or timed out. Check the selected backend and model.") from None

def omniroute_headers():
    key=os.environ.get("OMNIROUTE_API_KEY","").strip()
    if not key:
        path=Path(__file__).with_name("omniroute-key.txt")
        try:key=path.read_text(encoding="utf-8-sig").strip() if path.exists() else ""
        except OSError:raise InferenceError("Cannot read omniroute-key.txt.") from None
    if not key:raise InferenceError("Create an OmniRoute client key in Dashboard > API Keys, then save only that key in omniroute-key.txt beside assistant.py. Enter your NVIDIA key in OmniRoute > Providers > NVIDIA NIM.")
    if any(c.isspace() for c in key):raise InferenceError("The OmniRoute client key contains whitespace. Save only the key, without quotes.")
    return {"Authorization":"Bearer "+key}

def models(backend="ollama"):
    if backend=="omniroute":
        obj=request("http://127.0.0.1:20128/v1/models",timeout=5,headers=omniroute_headers())
        return sorted({m["id"] for m in obj.get("data",[]) if isinstance(m,dict) and isinstance(m.get("id"),str)})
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
        payload={"model":model,"messages":messages,"temperature":temperature,"max_tokens":tokens,"stream":False}
        if model=="nvidia/nvidia/nemotron-3.5-lightning-30b-a3b":
            payload["chat_template_kwargs"]={"enable_thinking":False}
            if schema:payload["response_format"]={"type":"json_schema","json_schema":{"name":"ultron_response","strict":True,"schema":schema}}
        obj = request("http://127.0.0.1:20128/v1/chat/completions",payload,headers=omniroute_headers())
        choice=obj["choices"][0]
        if choice.get("finish_reason")=="length":raise InferenceError("Model reply was truncated. Try a shorter question.")
        return choice["message"]["content"]
    raise InferenceError("Select Ollama or OmniRoute and a model.")
