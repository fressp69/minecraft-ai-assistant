"""Ultron conversational backend. No unrestricted tool execution."""
import json,re,urllib.request
from router import instant,valid
SYSTEM="""You are Ultron, also called Protocol, a witty Minecraft Java 1.21.11 SMP companion.
Answer normal conversation, quizzes, recipes, mechanics and farms. For shaped recipes describe every slot of the 3x3 grid, including empty slots. Distinguish Java and Bedrock. Understand PvP slang: drop means die, quick drop means die early in a fight, pop means activate a totem, gap means golden apple. Offer playful short banter without pretending to know anyone's actual skill. No combat automation.
You do not have live world data; never invent coordinates or observations. When relevant offer to locate a biome, structure or natural block, but do not execute the offer.
Return only JSON with keys answer (plain text, max 1800 chars), wiki (optional Minecraft Wiki article title), offer (optional locate structure NAME, locate biome NAME, locate natural block NAME), command (optional supported explicit request). Never output arbitrary URLs or commands. Only use command for explicit requested tracking or locating, never for questions, jokes or advice."""
def result(answer,wiki="",offer="",command=""):
    return {"answer":str(answer).replace("\u00a7","")[:1800],"wiki":wiki if isinstance(wiki,str) and re.fullmatch(r"[A-Za-z0-9_()' -]{1,80}",wiki) else "","offer":offer if isinstance(offer,str) and re.fullmatch(r"locate (structure|biome|natural block) [a-zA-Z0-9_:. -]{1,80}",offer) else "","command":command}
def offline(text):
    q=text.lower()
    if "grindstone" in q and any(k in q for k in ("craft","recipe","make")):
        return result("Grindstone (crafting table):\nTop: Stick | Stone slab | Stick\nMiddle: Plank | Empty | Plank\nBottom: Empty | Empty | Empty\nUse regular stone slab and wooden planks. Makes one grindstone.","Grindstone")
    if "iron farm" in q:
        return result("Java iron farms use villagers to summon iron golems. A typical panic-based design needs at least three eligible villagers who have slept recently, a controlled threat such as a zombie, and valid golem spawning space. Prevent spawns outside the platform and move golems to a collection chamber with hoppers. Exact layout and sleep cycles matter.","Iron Golem")
    return result("My conversation model isn't connected. Enable Ollama or OmniRoute for general questions. Exact tracking commands still work.")
# Ollama cloud does not currently support schema-constrained outputs.
SCHEMA={"type":"object","properties":{k:{"type":"string"} for k in ("answer","wiki","offer","command")},
        "required":["answer","wiki","offer","command"],"additionalProperties":False}

def cloud_model(model):
    return model.lower().endswith((":cloud","-cloud"))

def completion(messages,backend,model):
    if backend=="ollama":
        payload={"model":model,"messages":messages,"stream":False,
                 "options":{"temperature":0.3,"num_predict":500,"num_ctx":4096}}
        if not cloud_model(model):payload["format"]=SCHEMA
        else:payload["options"].pop("num_ctx",None)
        if model.lower().startswith("qwen3:"):payload["think"]=False
        url="http://127.0.0.1:11434/api/chat"
    elif backend=="omniroute":
        url="http://127.0.0.1:20128/v1/chat/completions"
        payload={"model":model,"messages":messages,"temperature":0.3,"max_tokens":500}
    else:raise ValueError("Unknown backend")
    req=urllib.request.Request(url,data=json.dumps(payload).encode(),headers={"Content-Type":"application/json"})
    with urllib.request.urlopen(req,timeout=35) as resp:
        data=json.loads(resp.read(131073))
    return data["message"]["content"] if backend=="ollama" else data["choices"][0]["message"]["content"]

def parse_response(raw):
    if not isinstance(raw,str) or len(raw)>120000:raise ValueError("Invalid response")
    raw=raw.strip()
    if raw.startswith(chr(96)*3):
        raw=re.sub(r"^```(?:json)?\s*","",raw,flags=re.I)
        raw=re.sub(r"\s*```$","",raw)
    obj=json.loads(raw)
    if not isinstance(obj,dict) or any(not isinstance(obj.get(k),str) for k in SCHEMA["required"]):
        raise ValueError("Invalid response fields")
    return obj

def respond(text,history,backend="none",model=""):
    text=text.strip()[:1000]
    direct=instant(text)
    if direct and "?" not in text:return result("",command=direct)
    if backend=="none" or not model:return offline(text)
    try:
        messages=[{"role":"system","content":SYSTEM+"\nJSON schema: "+json.dumps(SCHEMA)}]
        for t in history[-12:]:
            if isinstance(t,dict) and t.get("role") in ("user","assistant") and isinstance(t.get("content"),str):
                messages.append({"role":t["role"],"content":t["content"][:1000]})
        if messages[-1].get("role")!="user" or messages[-1].get("content")!=text:
            messages.append({"role":"user","content":text})
        obj=parse_response(completion(messages,backend,model))
        offer=obj.get("offer","")
        if not offer and obj.get("command","").startswith("locate "):offer=obj["command"]
        cmd=obj.get("command","")
        # A model may propose an allowed command only for an explicit imperative.
        # Java resolves identities and performs all world queries independently.
        if not valid(cmd) or not re.match(r"(?i)^(?:please\s+)?(?:highlight|track|show|hide|enable|disable|turn|stop|open|locate|find)\b",text) or "?" in text or re.match(r"(?i)^(add|mark|track|confirm)\s",cmd):
            cmd=""
        if cmd:return result("",command=cmd)
        return result(obj.get("answer") or "Would you like me to search?",obj.get("wiki",""),offer)
    except (OSError,ValueError,KeyError,TypeError,IndexError):
        r=offline(text)
        return r if r["wiki"] else result("My conversation model couldn't respond. Check the configured model and connection.")
