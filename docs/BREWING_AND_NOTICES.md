# Brewing guide and incoming player notices

Install the updated Fabric 1.21.11 assistant JAR in place of the old one and restart Minecraft. Stop any older companion, then start the v10 companion from J > Voice. Keep the existing config, Ollama model and ally list. The brewing panel and visual notices need neither Python nor an AI model. Spoken notices use the existing local companion with Microphone / speech enabled and its previously documented voice packages.

## Brewing stand panel

Opening any vanilla brewing stand automatically opens a read-only recipe panel beside it. The stand and its slots remain usable. The panel uses the existing GuiFx renderer, purple gradients, gold borders, palette, fade and local click/tab sounds. It repositions the stand and adjusts its width for supported GUI scales (320 scaled pixels and above); scroll inside the panel without scrolling the stand. Drag the gold title bar to move the guide independently. Its position is saved across reopening/restarting, clamped on-screen and adapted to GUI-scale changes. The < LIST control still returns to the list. DOCK restores the default position beside the stand. A manually moved panel can cover slots; move it or use DOCK to uncover them. Releasing a drag outside the panel still ends and saves the drag without forwarding it to inventory slots.

Click a potion, then select Base, +Power (strengthened) or +Time (lengthened). Drink, Splash and Ling. select bottle form. Scroll the detail area for actual effects/durations, fuel, water bottles and the ordered ingredient chain. Click < LIST to return. A single ingredient at each stage brews up to three bottles in the stand. Blaze powder fuel is separate from a Strength ingredient. Redstone and glowstone upgrades are alternatives, not cumulative.

All 19 vanilla brewable effect families are included: Invisibility, Turtle Master, Strength, Speed/Swiftness, Fire Resistance, Weaving, Instant Health, Regeneration, Slow Falling, Weakness, Instant Damage, Slowness, Poison, Leaping, Water Breathing, Night Vision, Oozing, Infestation and Wind Charging. Unsupported stronger/longer variants explicitly show Unavailable. Invisibility and Fire Resistance have no stronger variant; Instant Health has no longer variant; Weaving has neither upgrade. The guide never invents those variants.

The ingredient chains are checked against Minecraft 1.21.11's built-in BrewingRecipeRegistry; effect levels and durations come from actual potion components, including the item's duration scale for lingering potions. Splash duration is shown at its maximum. This is a vanilla reference: server plugins can alter brewing without exposing those custom rules to this client. The guide does not click, craft, move items or send inventory packets.

## Incoming allies and unknowns

Visual notices are enabled by default on worlds/SMPs where assistance is permitted, independently of highlight toggles and casual/aware mode. A saved per-world UUID identifies an ally; other players are Unknown. Loaded, alive, non-spectating players within render distance are observed, including invisible allies and unknowns when their positions are present in the client world. Invisible players can produce visual notices and directional speech. Notifications cannot discover positions that the server never sends. Player highlighting is stricter: invisible players are excluded both when targets are collected and immediately before drawing, including team-visible translucent players and players requested through named/all-entity tracking. Non-player marker visibility keeps its previous rules.

After a two-second quiet baseline on joining/enabling, entering within 64 blocks can trigger a notice. A player moving at least 12 blocks closer can trigger another after their 30-second cooldown. An 80-block outer boundary reduces edge flicker. Brief chunk unloads retain cooldowns; state resets on world changes. Notices are batched at most every three seconds, with up to three visible cards. Extra arrivals wait for the next batch. Idle nearby players are not repeatedly announced.

The cards use the existing theme, with green allies and gold unknowns, at the upper right. They include name, distance and direction relative to your facing, for example: “Ally Alex, 32 blocks to your left.” Direction/distance describe the detection moment. The system can also alert when you move toward another player; it does not claim to know their intent or prove that they are moving toward you.

J > HUD provides Incoming player notices, Notice voice alerts, Notify allies and Notify unknowns. Preferences persist across restarts. Server assistance remains opt-in. Passive alerts do not run through the model, change game features, enter conversation history, clear pending commands or change follow-up confirmations. Busy speech can skip an audio alert to avoid stale voice queues; the visual card remains.

## References and validation

- [Minecraft Wiki: brewing](https://minecraft.wiki/w/Brewing)
- [Minecraft 1.21.11 BrewingRecipeRegistry API](https://maven.fabricmc.net/docs/yarn-1.21.11%2Bbuild.4/net/minecraft/recipe/BrewingRecipeRegistry.html)
- [Fabric screen events](https://maven.fabricmc.net/docs/fabric-api-0.141.1%2B1.21.11/net/fabricmc/fabric/api/client/screen/v1/ScreenEvents.html)

Regression checks cover every advertised variant in all three bottle forms against the actual game registry, unavailable variants, real Strength effects/durations, non-overlapping GUI layouts, quiet baselines, entry/approach cooldowns, missing-player hysteresis, batch handling and the passive HTTP endpoint's command/confirmation isolation. Additional regression checks cover the separate alert/highlight visibility policies, saved draggable positions, screen-edge clamping and layout restoration after GUI-size changes. Minecraft client interaction and actual spoken audio still require in-game verification.
