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

def label(value,count=1):
    if isinstance(value,list):return "("+" or ".join(label(v,count) for v in value)+")"
    if not isinstance(value,str):raise ValueError("Unsupported recipe ingredient")
    tag=value.startswith("#")
    name=value.removeprefix("#").removeprefix("minecraft:").replace("_"," ")
    if tag:
        known={"planks":"wooden plank","wooden tool materials":"wooden plank",
               "coals":["minecraft:coal","minecraft:charcoal"],
               "smelts to glass":["minecraft:sand","minecraft:red_sand"]}
        name=known.get(name,"material from the "+name+" tag")
        if isinstance(name,list):return label(name,count)
    if name=="redstone":name="redstone dust"
    mass={"coal","charcoal","cobblestone","stone","glass","paper","string","redstone dust","gunpowder","bone meal","sand","red sand","glowstone dust","sugar","wheat","leather","clay","gravel","dirt","flint","obsidian","netherrack","soul sand","honeycomb"}
    if count!=1 and name not in mass and not name.endswith(("s","tag")):
        name=name[:-1]+"ies" if name.endswith("berry") else name+("es" if name.endswith(("ch","sh","x")) else "s")
    return name

def joined(parts):
    if len(parts)<2:return "".join(parts)
    if len(parts)==2:return " and ".join(parts)
    return ", ".join(parts[:-1])+", and "+parts[-1]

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
    if kind=="minecraft:crafting_shaped":
        values=[recipe["key"][c] for row in recipe["pattern"] for c in row if c!=' ']
    elif kind=="minecraft:crafting_shapeless":
        values=recipe["ingredients"]
    elif kind=="minecraft:smithing_transform":
        values=[recipe[k] for k in ("template","base","addition")]
    else:
        values=[recipe["ingredient"]]
    # Count occupied slots, including repeated symbols; alternatives are one slot.
    ingredients=Counter(json.dumps(v,sort_keys=True) for v in values)
    reply="It's "+joined([str(n)+" "+label(json.loads(v),n) for v,n in ingredients.items()])+"."
    stations={"minecraft:smelting":"a furnace","minecraft:blasting":"a blast furnace","minecraft:smoking":"a smoker","minecraft:campfire_cooking":"a campfire","minecraft:stonecutting":"a stonecutter","minecraft:smithing_transform":"a smithing table"}
    if kind in stations:reply+=" Use "+stations[kind]+"."
    if count!=1:reply+=" Makes "+str(count)+" "+label(recipe["result"]["id"],count)+"."
    return {"answer":reply,"wiki":title}
