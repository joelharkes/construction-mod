# Construction Mod: design

> Living document: what the mod does and why, decisions, ideas and open questions.
> "Built" describes what exists. Everything not built yet lives in "First version" or "Ideas".

## Vision

Add construction to Minecraft: a **blueprint** is an item for one building. Click the ground with it and the
building is built there.

- **Survival:** you have to pay somehow to make a blueprint.
- **Creative:** blueprints are free, straight from the creative menu.

## Built

### Blueprints
- **Right-click the ground** with a blueprint: the building appears in front of you, with its door facing you. The floor
  replaces the top layer of the ground, so you walk straight in.
- Used up in survival, kept in creative. In creative, blueprints are in the **Construction** tab.
- The whole place is checked first: it is **everything or nothing**, and a refused blueprint is not used up.
  - The floor may replace natural ground (dirt, grass, sand, stone, gravel, ...: tag `building_ground`). At least half
    of the floor needs ground under it.
  - Above the floor only plants and leaves are cleared (tag `building_clears`). Anything else is in the way: a short
    message says what, and red dust marks those blocks (only you see it). Water and lava are in the way too.
  - Refused when a player or mob stands in the place, and in spawn protection, outside the world border or world height.

### Drafting Table
- Lists the buildings with their size and price. You pay with materials from your inventory; any wood and any wool color
  count. Free in creative.
- Recipe: 3 paper on top, then planks, a crafting table, planks, and planks in the two bottom corners.
- A price is at least what the blocks of the building are worth, so building and breaking it down gives no profit.

### Buildings
| Building | Size | Price | Inside |
|----------|------|-------|--------|
| Starter Hut | 7 × 7, 8 high | 60 logs, 24 cobblestone, 5 glass, 3 wool, 1 coal | bed, crafting table, empty chest, 2 torches |

### How it works
- Each building is a vanilla structure file (`data/construction_mod/structure/<name>.nbt`). The hut is made by
  `tools/make_buildings.py`; a file saved with a Structure Block in the game works too, if its front is south.
- Prices are in code (`Buildings.java`), because the game client needs them for the screen. So data packs can change how a
  building looks, but not add a new one yet.

## Risks & things to watch

- **Destroying things:** a building must never silently overwrite chests, other block entities, bedrock or someone's house.
- **Free items:** if a blueprint costs less than the blocks in it, players can build and break it for profit.
  Chests in a building must not contain free loot by accident.
- **Protection:** respect spawn protection, world height, the world border and unloaded chunks. Claim mods need a look too.
- **Lag:** big buildings placed in one tick can freeze a server. Spread them over ticks when they get large.
- **Uneven ground:** a building on a slope floats or gets buried. Needs a rule.

## Open questions

1. **"Adventure mode":** read as normal Survival. In Minecraft's real Adventure game mode blueprints do nothing now, because
   players can't place blocks there. Should they?
2. **Hills:** the ground must be nearly flat now: one block of dirt above floor level is already in the way. Should a building
   dig into a slope and fill gaps below it?
3. **Instant or animated?** Everything appears at once now. Block by block would look great, and big buildings will need it.
4. **Undo?** Can you take a building back (and get the blueprint back)?
5. **Which buildings next?** The Drafting Table has room for 4 before it needs scrolling.
6. **Name:** "Construction Mod" (`construction_mod`) is a working name. Renaming is easy until the first release.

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
| 2026-12-29 | Pay with materials at a Drafting Table that lists all buildings; a price is at least what the blocks are worth. First building: the Starter Hut. |
| 2026-12-29 | Chosen while building, open to change: a blueprint is used up after one building; the building appears at once; only natural ground and plants are replaced. |

## Playtest checklist

Things that are built but not confirmed in the game yet.

- [ ] Creative: take the Starter Hut from the Construction tab and place it. Does it land where you expect?
- [ ] Survival: craft a Drafting Table, pay for the hut, build it. Is the price fair? Too much wood?
- [ ] Try it in a normal world with hills, trees and water. How often is it refused, and is the message clear?
- [ ] Open the door, sleep in the bed, use the chest. Does everything in the hut work?
- [ ] Two players on LAN: does the other player see the building right away?
- [ ] Dedicated server: a full play session.
