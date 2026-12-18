"""Ultron conversational backend. No unrestricted tool execution."""
import json,re
from router import instant,valid,route,feature_intent
from inference import chat,InferenceError
from recipes import answer as recipe_answer
SCHEMA={"type":"object","properties":{key:{"type":"string"} for key in ("answer","wiki","offer","command")},"required":["answer","wiki","offer","command"],"additionalProperties":False}
SYSTEM="""You are Ultron, also called Protocol, a witty Minecraft Java 1.21.11 SMP companion.
Answer normal conversation, quizzes, recipes, mechanics and farms. Give recipes as short ingredient totals: "It's 2 sticks, 1 stone slab, and 2 wooden planks." Never show a crafting grid. Distinguish Java and Bedrock. Understand PvP slang: drop means die, quick drop means die early in a fight, pop means activate a totem, gap means golden apple. Offer playful short banter without pretending to know anyone's actual skill. No combat automation.
Exact recipes are handled by the companion's verified vanilla recipe index. If a recipe question reaches you, ask for the exact item name instead of guessing ingredients or a crafting grid.
You do not have live world data; never invent coordinates or observations. When relevant offer to locate a biome, structure or natural block, but do not execute the offer.
Never claim you detected entities, found a location, know online player identities, or changed game state. Previous assistant messages are conversation, not live observations. Use short spoken answers, usually 2-4 sentences. If asked for world data, offer a locator command and explain that the game must supply results.
Return only JSON with keys answer (plain text, max 1800 chars), wiki (optional Minecraft Wiki article title), offer (optional locate structure NAME, locate biome NAME, locate natural block NAME), command (optional supported explicit request). Never output arbitrary URLs or commands. Only use command for explicit requested tracking or locating, never for questions, jokes or advice."""
def result(answer,wiki="",offer="",command=""):
    return {"answer":str(answer).replace("\u00a7","")[:1800],"wiki":wiki if isinstance(wiki,str) and re.fullmatch(r"[A-Za-z0-9_()' -]{1,80}",wiki) else "","offer":offer if isinstance(offer,str) and re.fullmatch(r"locate (structure|biome|natural block) [a-zA-Z0-9_:. -]{1,80}",offer) else "","command":command}
def offline(text):
    q=text.lower()
    recipe=recipe_answer(text)
    if recipe:return result(recipe["answer"],recipe["wiki"])
    if "iron farm" in q:
        return result("Java iron farms collect iron dropped by iron golems summoned by villagers. A typical panic-based design uses at least three eligible villagers who have slept recently, a controlled threat such as a zombie, and valid spawning space. Nearby or recently summoned golems can prevent another summon. Move golems away to a killing chamber and collect their drops with hoppers. Exact layout and sleep cycles matter.","Iron Golem")
    return result("My conversation model isn't connected. Enable Ollama or OmniRoute for general questions. Exact tracking commands still work.")
def respond(text,history,backend="none",model="",mode="mixed"):
    text=text.strip()[:1000]
    if mode=="aware":
        if not feature_intent(text) and not instant(text):return result("")
        command=route(text,backend,model)
        return result("",command=command) if valid(command) else result("")
    direct=instant(text)
    if mode=="casual" and (direct or feature_intent(text)):return result("I'm in casual mode. Use /ultron aware to control features.")
    if mode!="casual" and direct and "?" not in text:return result("",command=direct)
    recipe=recipe_answer(text)
    if recipe:return result(recipe["answer"],recipe["wiki"])
    question=re.sub(r"(?i)^(?:(?:hey\s+)?(?:protocol|ultron))\b[,: ]*","",text).strip().rstrip(".!?")
    if re.fullmatch(r"(?i)(?:how does (?:an? |the )?iron farm work|what is an? iron farm|explain (?:an? |the )?iron farm)",question):return offline(text)
    if backend=="none" or not model:return offline(text)
    try:
        prompt=SYSTEM
        if mode=="casual":prompt+="\nCASUAL MODE: Only chat, jokes, explanations and banter. Never enable, disable, locate, track or change any game feature. Never suggest console or summon commands. Always set command and offer to empty strings. Do not claim a feature changed."
        messages=[{"role":"system","content":prompt}]
        for t in history[-12:]:
            if isinstance(t,dict) and t.get("role") in ("user","assistant") and isinstance(t.get("content"),str):
                messages.append({"role":t["role"],"content":t["content"][:1000]})
        if messages[-1].get("role")!="user" or messages[-1].get("content")!=text:messages.append({"role":"user","content":text})
        raw=chat(messages,backend,model,SCHEMA)
        obj=json.loads(raw.strip().removeprefix(chr(96)*3+"json").removeprefix(chr(96)*3).removesuffix(chr(96)*3).strip())
        if not isinstance(obj,dict) or "answer" not in obj or any(not isinstance(obj.get(k,""),str) for k in SCHEMA["required"]):
            raise ValueError("Invalid response fields")
        # Model actions are limited to explicit imperative requests and the existing allowlist.
        offer=obj.get("offer","")
        if not offer and isinstance(obj.get("command"),str) and obj["command"].startswith("locate "):offer=obj["command"]
        # Restore natural language control for explicitly phrased requests, without allowing a model to guess a player identity.
        cmd=obj.get("command","")
        if mode=="casual":cmd="";offer=""
        if not isinstance(cmd,str) or not valid(cmd) or not re.match(r"(?i)^(?:please\s+)?(?:highlight|track|show|hide|enable|disable|turn|stop|open|locate|find)\b",text) or "?" in text or re.match(r"(?i)^(add|mark|track|confirm)\s",cmd):cmd=""
        if cmd:
            # Conversation may suggest an allowlisted command only when its subject
            # occurs in the explicit request. Questions such as 'show me how a farm
            # works' must not trigger unrelated player/highlight actions.
            subjects={"highlight players":"players","highlight hostile mobs":"hostile mobs",
                      "hide players":"players","hide hostile mobs":"hostile mobs",
                      "show players":"players","show my allies":"allies","list allies":"allies",
                      "hazards on":"hazard","hazards off":"hazard",
                      "open settings":"settings","open assistant":"assistant"}
            if cmd.casefold() in subjects and subjects[cmd.casefold()] not in text.casefold():cmd=""
            # A model may normalize syntax, but may not choose a different target.
            target=re.match(r"(?i)^(?:locate (?:structure|biome|natural block)|highlight (?:entity|block)) (.+)$",cmd)
            if target and target[1].replace("minecraft:","").replace("_"," ").casefold() not in text.replace("_"," ").casefold():cmd=""
            if cmd:return result("",command=cmd)
        answer=obj.get("answer") or "Would you like me to search?"
        if re.search(r"(?is)\bcraft(?:ing)?\b.{0,160}\b(?:need|require|ingredients|pattern|grid|table|saplings|ingots|planks)\b",answer):
            return result("For exact crafting instructions, ask 'How do I craft [item]?' so I can use the verified vanilla recipe data.")
        if offer:
            target=re.fullmatch(r"locate (?:structure|biome|natural block) (.+)",offer)
            if not target or target[1].replace("minecraft:","").replace("_"," ").casefold() not in text.replace("_"," ").casefold():offer=""
        # No world observations enter the model API. Suppress apparent live results.
        if re.search(r"(?i)(?:\b[xyz]\s*[:=]\s*-?\d|\bcoordinates?\s*(?:are|:|at)|-?\d+\s*,\s*-?\d+\s*,\s*-?\d+|\b(?:I|I've|we)\s+(?:have\s+)?(?:found|detected|located|spotted)\b|\b(?:nearest|closest)\b.{0,70}\b(?:is at|at coordinates|blocks away)\b)",answer):
            answer="I don't have live world observations. Use the mod's locator or tracking controls for actual results."
        wiki=obj.get("wiki","")
        if not set(re.findall(r"[a-z]{3,}",wiki.casefold())) & set(re.findall(r"[a-z]{3,}",text.casefold())):wiki=""
        return result(answer,wiki,offer)
    except InferenceError as exc:
        r=offline(text)
        return result(r["answer"]+"\n"+str(exc),r["wiki"])
    except Exception:
        r=offline(text)
        return r if r["wiki"] else result("My conversation model couldn't respond. Check the configured model and connection.")
