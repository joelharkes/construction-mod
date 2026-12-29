# Construction Mod: design

> Living document: what the mod does and why, decisions, ideas and open questions.
> "Built" describes what exists. Everything not built yet lives in "First version" or "Ideas".

## Vision

Add construction to Minecraft: a **blueprint** is an item for one building. Click the ground with it and the
building is built there.

- **Survival:** you have to pay somehow to make a blueprint.
- **Creative:** blueprints are free, straight from the creative menu.

## Built

Nothing yet: the mod loads, but adds nothing to the game.

## First version (proposal, not agreed yet)

The smallest version that shows whether the idea is fun:

1. One blueprint item for one small building (e.g. a starter hut), in its own creative tab.
2. Right-click the ground: the building appears in front of the player, turned to face them. The blueprint is
   used up in survival and kept in creative.
3. It refuses, with a short message, when the building would hit something it must not replace.
4. A way to pay for it in survival (open question 1).

After that: more buildings, a see-through preview before building, building block by block.

### Technical direction (proposal)

- Store each building as a vanilla structure file (`data/construction_mod/structure/<name>.nbt`), made in the game with
  a Structure Block. New buildings then need no code, and data packs can add their own.
- One `BlueprintItem` class; which building it is goes in a data component on the stack, not one item class per building.
- Place with vanilla `StructureTemplate.placeInWorld` + `StructurePlaceSettings` (rotation, ignore entities), on the
  server only.

## Risks & things to watch

- **Destroying things:** a building must never silently overwrite chests, other block entities, bedrock or someone's house.
- **Free items:** if a blueprint costs less than the blocks in it, players can build and break it for profit.
  Chests in a building must not contain free loot by accident.
- **Protection:** respect spawn protection, world height, the world border and unloaded chunks. Claim mods need a look too.
- **Lag:** big buildings placed in one tick can freeze a server. Spread them over ticks when they get large.
- **Uneven ground:** a building on a slope floats or gets buried. Needs a rule.

## Open questions

1. **How do you pay in survival?** The blocks of the building, emeralds, a fixed recipe, XP, or a mix? And where: a normal
   crafting table, or a special drafting table that lists all buildings with their prices?
2. **"Adventure mode":** the request said adventure mode; read here as normal Survival. Should blueprints also work in
   Minecraft's real Adventure game mode, where players normally can't place blocks?
3. **Used up or reusable?** Is a blueprint gone after one building?
4. **Instant or animated?** Everything at once, or block by block?
5. **What may a building replace?** Only air and plants, or also dig into dirt and stone?
6. **Undo?** Can you take a building back (and get the blueprint back)?
7. **Which buildings first?**
8. **Name:** "Construction Mod" (`construction_mod`) is a working name. Renaming is easy until the first release.

## Ideas

- See-through preview of the building before you place it; turn it with a key or scroll.
- Make your own blueprint from something you built.
- Different sizes or wood types of the same building, or wood that matches the biome.
- Rare blueprints as loot or from villagers.

## Decisions

| Date | Decision |
|------|----------|
| 2026-12-29 | Repo created: Fabric, Minecraft 26.2, mod ID `construction_mod` (working name), same stack as PAM and the other mods in `~/dev`. Separate mod: it does not need PAM. |
| 2026-12-29 | Blueprints are items that build a building where you click. They cost something in survival and are free in creative. |

## Playtest checklist

Things that are built but not confirmed in the game yet.

- [ ] Start the game (VS Code: Ctrl+F5). Does Minecraft open, and is Construction Mod loaded?
