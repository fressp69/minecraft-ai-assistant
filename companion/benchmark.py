"""Opt-in model probe. Never executes returned commands."""
import json,time
from conversation import completion,parse_response,SYSTEM,SCHEMA
PROMPTS=["Ultron, how does an iron farm work?","How do I craft a grindstone?",
         "Do you think Z4 would quick drop?","Locate the nearest ancient city.",
         "Add Z4 to our allies list.","What about a cherry grove?"]

def run(model):
    ok=0
    for prompt in PROMPTS:
        start=time.perf_counter()
        try:
            raw=completion([{"role":"system","content":SYSTEM+"\nJSON schema: "+json.dumps(SCHEMA)},
                            {"role":"user","content":prompt}],"ollama",model)
            obj=parse_response(raw)
            ok+=1
            print(f"{time.perf_counter()-start:.2f}s | JSON valid | {prompt}")
            print(json.dumps(obj,ensure_ascii=False)[:500])
        except (OSError,ValueError,KeyError,TypeError,IndexError) as exc:
            print(f"{time.perf_counter()-start:.2f}s | failed | {prompt} | {type(exc).__name__}")
    print(f"Valid JSON responses: {ok}/{len(PROMPTS)}. Review accuracy separately.")
    try:
        from launch import api
        for m in api("/api/ps").get("models",[]):
            print("Resident:",m.get("name"),"bytes:",m.get("size"),"VRAM bytes:",m.get("size_vram"))
    except (OSError,ValueError):print("Resident memory unavailable")
