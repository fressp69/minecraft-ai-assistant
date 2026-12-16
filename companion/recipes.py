"""Vanilla Java 1.21.11 recipes, read from a hash-verified official client."""
from collections import Counter
import json
from pathlib import Path
import re

DATA=json.loads(Path(__file__).with_name("recipes-1.21.11.json").read_text(encoding="utf-8"))
PRIORITY={"minecraft:crafting_shaped":0,"minecraft:crafting_shapeless":1,
          "minecraft:smelting":2,"minecraft:blasting":3,"minecraft:smoking":4,
          "minecraft:campfire_cooking":5,"minecraft:stonecutting":6,"minecraft:smithing_transform":7}
INDEX={}
for recipe in DATA["recipes"].values():
    result=recipe.get("result",{})
    if isinstance(result,dict) and isinstance(result.get("id"),str) and recipe["type"] in PRIORITY:
        INDEX.setdefault(result["id"].removeprefix("minecraft:"),[]).append(recipe)
for variants in INDEX.values():variants.sort(key=lambda r:PRIORITY[r["type"]])

def label(value):
    if isinstance(value,list):return " or ".join(label(v) for v in value)
    if not isinstance(value,str):raise ValueError("Unsupported recipe ingredient")
    tag=value.startswith("#")
    name=value.removeprefix("#").removeprefix("minecraft:").replace("_"," ")
    return ("Any "+name) if tag else name.capitalize()

def answer(text):
    q=re.sub(r"(?i)^(?:(?:hey\s+)?(?:protocol|ultron))\b[,: ]*","",text.strip()).rstrip(".!?").lower()
    match=re.search(r"\b(craft|make|smelt)\s+(?:(?:a|an|the|some)\s+)?([a-z0-9_: -]+?)(?:\s+(?:in|on|using|for|with)\b.*)?$",q)
    target=match[2] if match else None
    if match and match[1]=="make" and any(word in target.split() for word in ("farm","house","base","trap","portal")):return None
    if target is None:
        match=re.search(r"\b(?:crafting )?recipe (?:for|of)\s+(?:(?:a|an|the)\s+)?([a-z0-9_: -]+)$",q)
        if match:target=match[1]
    if target is None:
        match=re.fullmatch(r"([a-z0-9_: -]+?) (?:crafting )?recipe",q)
        if match:target=match[1]
    if target is None:return None
    target=target.strip().replace(" ","_").removeprefix("minecraft:")
    aliases={"crafting_bench":"crafting_table","redstone_dust":"redstone","wooden_planks":"oak_planks"}
    target=aliases.get(target,target)
    if target not in INDEX and target.endswith("s") and target[:-1] in INDEX:target=target[:-1]
    variants=INDEX.get(target,[])
    if not variants:return {"answer":"I can't match that to a supported vanilla Java 1.21.11 recipe. Give the exact item name or ID; I won't guess the ingredients.","wiki":""}
    recipe=variants[0]
    title=target.replace("_"," ").capitalize()
    kind=recipe["type"]
    count=recipe["result"].get("count",1)
    lines=[title+" — vanilla Java 1.21.11"]
    if kind=="minecraft:crafting_shaped":
        rows=list(recipe["pattern"])
        rows+=['']*(3-len(rows))
        for name,row in zip(("Top","Middle","Bottom"),rows):
            lines.append(name+": "+" | ".join(label(recipe["key"][c]) if c!=' ' else "Empty" for c in row.ljust(3)))
        lines.append("Crafting table; this pattern may be shifted where space permits.")
    elif kind=="minecraft:crafting_shapeless":
        ingredients=Counter(label(v) for v in recipe["ingredients"])
        lines.append("Shapeless: "+", ".join(str(n)+" x "+name for name,n in ingredients.items())+". Slot order does not matter.")
    elif kind=="minecraft:smithing_transform":
        lines.append("Smithing table: "+" + ".join(label(recipe[k]) for k in ("template","base","addition"))+".")
    else:
        stations={"minecraft:smelting":"Furnace","minecraft:blasting":"Blast furnace","minecraft:smoking":"Smoker","minecraft:campfire_cooking":"Campfire","minecraft:stonecutting":"Stonecutter"}
        lines.append(stations[kind]+": "+label(recipe["ingredient"])+".")
    lines.append("Makes "+str(count)+". Server datapacks can change vanilla recipes.")
    return {"answer":"\n".join(lines),"wiki":title}
