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
- **Live preview:** while you hold a blueprint you see the building where you point (up to 24 blocks away), see-through:
  green if it fits, red if not, with a message why. Hills, foundations and sliding walls are included: what you see is what
  you get. Chests are drawn as barrels and water as blue glass; beds are not drawn. After building it is gone for 2 seconds, so you see the result.
- **Right-click** builds what you see, with its door facing you. The floor replaces the top layer of the ground, so you walk
  straight in.
- **Sneak + right-click** pins the preview, so you can walk around it. Right-click builds it, sneak + right-click lets go.
- Used up in survival, kept in creative. In creative, blueprints are in the **Construction** tab.
- The whole place is checked first: it is **everything or nothing**, and a refused blueprint is not used up.
  - The floor may replace natural ground (dirt, grass, sand, stone, gravel, ...: tag `building_ground`).
  - Above the floor, plants and leaves are cleared (tag `building_clears`). Anything else, also a tree trunk or ore, is in
    the way: a short message says what, and red dust marks those blocks (only you see it). Water and lava too.
  - Refused when a player, monster or armor stand is in the place, and in spawn protection, outside the world border or
    world height. Animals and villagers are moved to you instead.
- **Hills:** the block you click sets the floor height.
  - Ground higher than the floor is dug away, but only a real hill: ground without gaps from the floor up. Ground above a
    gap could be someone's roof. Dug blocks are gone.
  - Where the ground is lower there comes a foundation: cobblestone on the outside, dirt inside.
  - Up to 4 blocks up or down, or a third of the building's longest side if that is more (Castle: 7). More: "too steep".
- **Roads and bridges line up:** point at the end of a road, a crossing or a bridge (also a bit beside it) and the next piece
  goes on from there, at the same height. Every open side has the same row of blocks; that is how they find each other.
  A bridge goes over water and gaps, with a pillar every 8 blocks down to the ground (if that is within 24 blocks).
- **The Pirate Ship lies in the water:** point at the water. The back with the ladder is towards you. It digs into a shallow bottom.
- **Below the ground (Mine Entrance):** the shaft also digs through ores, water and lava; its stone walls keep the rest out.
  You get what the ores drop (as with an iron pickaxe). A chest or someone's cellar in the way: refused.
- **Wall pieces slide:** when a wall or corner doesn't fit where you click, it moves sideways until it does (the clicked block
  stays inside). So click the ground right beside the end of a wall, in line with its front, and the next piece touches it.

### Drafting Table
- Like a picture book. On the left 7 groups (Homes, Work, Defence, Roads, Adventure, Redstone Machines, Redstone Parts) and the
  names in the group (scroll with the mouse wheel or the bar). On the right the building in 3D (drag to turn it), its size, one
  line about what it is for, and the price: what you have / what you need, green or red.
- You pay with materials from your inventory; any wood and any wool color count. Free in creative.
- There is room for about 7 groups on one row. More groups later need a second row or tabs on the side.
- Recipe: 3 paper on top, then planks, a crafting table, planks, and planks in the two bottom corners.
- A price is at least what the blocks of the building are worth, so building and breaking it down gives no profit.

### Buildings
| Building | Size | Price | What it has |
|----------|------|-------|-------------|
| Starter Hut | 7 × 7, 8 high | 60 logs, 24 cobblestone, 5 glass, 3 wool, 1 coal | bed, crafting table, chest |
| Big House | 13 × 11, 15 high | 240 logs, 200 cobblestone, 12 glass, 6 wool, 20 coal, 2 iron | two floors, kitchen, 2 beds |
| Farm House | 17 × 12, 9 high | 95 logs, 60 cobblestone, 4 glass, 6 wool, 2 coal, 36 wheat, 46 seeds | 2 fields with water, animal pen, hay, 2 beds |
| Castle | 21 × 21, 13 high | 45 logs, 1300 cobblestone, 5 glass, 14 wool, 130 coal, 6 iron | 4 towers with ladders, walkways, gate, throne room |
| Restaurant | 13 × 12, 9 high | 135 logs, 140 cobblestone, 8 glass, 26 wool, 18 coal, 12 iron | kitchen, 4 tables inside, 2 on the terrace |
| Well | 4 × 4, 6 high | 10 logs, 24 cobblestone, 1 coal, 1 iron | endless water |
| Storage Room | 13 × 11, 11 high | 270 logs, 90 cobblestone, 4 glass, 2 coal, 4 iron, 8 copper | 24 double chests, copper chest, crafting table |
| Stone Wall | 8 × 2, 6 high | 76 cobblestone, 6 coal | walkway on the inside |
| Stone Wall Corner | 5 × 5, 8 high | 5 logs, 128 cobblestone, 12 coal | tower with a ladder, a way onto the walls |
| Stone Wall Gate | 8 × 2, 8 high | 2 logs, 72 cobblestone, 6 coal | double doors, torches; the walkway goes on over it |
| Wooden Wall | 8 × 1, 5 high | 20 logs, 8 cobblestone | |
| Wooden Wall Corner | 3 × 3, 8 high | 32 logs, 9 cobblestone | lookout with a ladder |
| Wooden Wall Gate | 8 × 1, 7 high | 24 logs, 8 cobblestone, 1 coal | double doors, torches |
| Mine Entrance | 7 × 7, 8 high, 20 deep | 65 logs, 510 cobblestone, 2 glass, 3 coal | ladder shaft with floors, a room at the bottom with doors to 3 sides |
| Animal Barn | 15 × 13, 13 high | 200 logs, 130 cobblestone, 5 glass, 2 coal, 6 iron, 36 wheat | 4 pens with gates and water, hay |
| Greenhouse | 11 × 9, 10 high | 55 logs, 70 cobblestone, 160 glass, 10 coal, 12 each of wheat seeds, carrots, potatoes, beetroot seeds | 4 crops, water, composter |
| Enchanting Library | 11 × 12, 11 high | 150 logs, 180 cobblestone, 8 glass, 20 coal, 8 iron, 57 books | 18 bookshelves around a marked place for your enchanting table (level 30), lectern |
| Smithy | 11 × 9, 13 high | 60 logs, 315 cobblestone, 3 glass, 18 coal, 16 iron | furnaces, blast furnace, smithing table, grindstone, marked place for your anvil |
| Nether Portal Shrine | 10 × 7, 9 high | 15 logs, 125 cobblestone, 20 coal, 14 obsidian | a real portal frame; light it yourself |
| Treehouse | 11 × 11, 17 high | 160 logs, 4 glass, 3 wool, 1 coal, 2 iron | ladder, balcony, bed |
| Pirate Ship | 9 × 25, 19 above the water | 235 logs, 3 glass, 95 wool, 2 coal, 4 iron | cabin with bed, hold, 2 masts, flag |
| Lighthouse | 9 × 9, 26 high | 55 logs, 195 cobblestone, 28 glass, 28 coal, 94 sand, 94 gravel, 12 red dye, 12 white dye | ladder to a balcony around the fire |
| Windmill | 13 × 8, 16 high | 130 logs, 80 cobblestone, 3 glass, 19 wool, 8 coal, 1 iron, 27 wheat | mill with a grindstone, a loft with a bed (the sails don't turn) |
| Watchtower | 5 × 5, 14 high | 80 logs, 25 cobblestone, 1 coal, 1 iron | ladder, lookout |
| Arena | 17 × 17, 7 high | 50 logs, 585 cobblestone, 45 coal, 81 sand | sand ring with a fence, 2 rows of seats, 2 gates |
| Road | 5 × 8 | 3 logs, 40 cobblestone, 3 coal, 2 iron | 2 lampposts |
| Road Corner (Right / Left) | 5 × 5 | 2 logs, 25 cobblestone, 2 coal, 1 iron | lamppost |
| Road Crossing | 5 × 5 | 3 logs, 25 cobblestone, 2 coal, 2 iron | open on all sides |
| Bridge | 5 × 8 | 1 log, 58 cobblestone, 5 coal, 2 iron | walls with lanterns |

**Redstone machines** have a tidy front with walls; the mechanism is open at the back, so you can see how it works.

| Machine | Size | Price | What it does |
|---------|------|-------|--------------|
| Automatic Door | 8 × 5, 6 high | 9 logs, 75 cobblestone, 11 coal, 4 iron | Walk up to it and it opens. |
| Piston Door | 10 × 6, 6 high | 5 logs, 150 cobblestone, 20 coal, 4 iron, 30 redstone, 4 slimeballs | Pull the lever and the wall opens. |
| Drawbridge | 8 × 8, 6 high | 1 log, 150 cobblestone, 20 coal, 35 iron, 12 redstone | Pull the lever and the bridge falls open. |
| Secret Code Door | 10 × 5, 5 high | 2 logs, 110 cobblestone, 15 coal, 2 iron, 15 redstone | Levers 1 and 3 up, 2 and 4 down. |
| Sugar Cane Farm | 10 × 5, 7 high | 30 logs, 245 cobblestone, 25 coal, 30 glass, 12 iron, 30 redstone, 7 quartz, 7 sugar cane, 7 sand | Cuts itself when the cane is high. |
| Melon Farm | 7 × 4, 7 high | 45 logs, 115 cobblestone, 10 coal, 20 glass, 50 iron, 30 redstone, 4 quartz, 4 melon seeds | Breaks melons and puts them in a chest. |
| Egg Farm | 4 × 4, 5 high | 25 logs, 25 cobblestone, 3 coal, 15 glass, 20 iron | Bring chickens. The eggs go in the chest. |
| Wheat Farm | 7 × 10, 6 high | 15 logs, 195 cobblestone, 25 coal, 10 glass, 35 iron, 30 seeds, 15 redstone, 6 string | Press the button to harvest. Press again to stop. |
| Super Smelter | 7 × 3, 6 high | 55 logs, 70 cobblestone, 6 coal, 1 glass, 60 iron | 4 furnaces. Put coal in at the back. |
| Item Sorter | 9 × 5, 6 high | 50 logs, 135 cobblestone, 35 coal, 3 glass, 80 iron, 30 redstone, 3 quartz | Sorts cobblestone, coal and iron into chests. |
| Water Elevator | 5 × 4, 16 high | 65 logs, 115 cobblestone, 20 coal, 20 glass, 1 soul sand | Bubbles take you up. Jump to go down. |
| Night Light | 3 × 3, 5 high | 4 logs, 9 cobblestone, 2 coal, 3 glass, 20 redstone, 3 quartz, 20 glowstone dust | Turns on by itself when it gets dark. |
| Target Range | 7 × 11, 6 high | 25 logs, 45 cobblestone, 7 coal, 30 wheat, 25 redstone, 12 glowstone dust, 35 sand | Hit a target and its lamp turns on. |
| Minecart Station | 5 × 9, 6 high | 20 logs, 60 cobblestone, 8 coal, 2 iron, 20 redstone, 3 gold | Bring a minecart and press the button. |

**Redstone parts** are as small as they can be, without walls, to build your own machines with. The signal goes in on the green
wool (with a lever or button to try it) and comes out on the red wool at the back.

| Part | Size | Price | What it does |
|------|------|-------|--------------|
| Timer | 5 × 6, 2 high | 3 logs, 65 cobblestone, 9 coal, 2 wool, 45 redstone | The signal comes out 5 seconds later. |
| Blinker | 3 × 5, 2 high | 1 log, 25 cobblestone, 3 coal, 2 wool, 15 redstone | On, off, on, off... The lever stops it. |
| On/Off Button | 1 × 4, 2 high | 1 log, 6 cobblestone, 1 coal, 2 wool, 7 copper, 5 redstone, 1 quartz, 1 blaze rod, 1 honeycomb | Press for on. Press again for off. |
| Memory | 4 × 4, 2 high | 1 log, 20 cobblestone, 3 coal, 3 wool, 8 redstone | Left button: on. Right button: off. It stays. |
| NOT Gate | 1 × 5, 2 high | 1 log, 5 cobblestone, 1 coal, 2 wool, 3 redstone | Turns on into off, and off into on. |
| AND Gate | 3 × 5, 3 high | 2 logs, 25 cobblestone, 3 coal, 3 wool, 11 redstone | On when both levers are on. |
| OR Gate | 3 × 4, 2 high | 1 log, 20 cobblestone, 2 coal, 3 wool, 10 redstone | On when one of the levers is on. |
| Signal Lift | 1 × 4, 6 high | 1 log, 12 cobblestone, 2 coal, 3 wool, 6 redstone | Takes a signal 4 blocks up. |

Chests are empty. The filters of the Item Sorter hold some of the things they sort (they are in the price). The Storage Room is made for a **copper golem** (not included: put a carved pumpkin on a copper block): it
carries things from the copper chest in the middle to the other chests. From the floor it reaches the lowest 2 of the 3
rows; the top row is for the player. The stone strip marks room for more copper chests.

Wall pieces: the front is the outside. Walls can go on from both sides of a corner and from its back, so
place a corner standing outside.

### How it works
- Each building is a vanilla structure file (`data/construction_mod/structure/<name>.nbt`). They are made by
  `tools/make_buildings.py`; a file saved with a Structure Block in the game works too, if its front is south.
- The client and the server use the same check (`Placement.find`), so the preview can't promise something else than what is
  built. The client only sends the place and direction; the server checks everything again.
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
2. **Instant or animated?** Everything appears at once now. Block by block would look great, and big buildings will need it.
3. **Undo?** Can you take a building back (and get the blueprint back)?
4. **Roads on slopes?** Pieces only join at the same height. Would a "road going up" piece help?
5. **Name:** "Construction Mod" (`construction_mod`) is a working name. Renaming is easy until the first release.

## Ideas

- Turn the preview with a key or scroll (now: turn yourself, or pin it).
- Make your own blueprint from something you built.
- Different sizes or wood types of the same building, or wood that matches the biome.
- Rare blueprints as loot or from villagers.
- Tree farm: a button feeds bone meal to birch saplings and pistons push the trunks into a stack; you chop it yourself (no normal block
  can chop a log, except TNT). Or a bamboo farm: fully automatic, but gives no logs.
- More redstone: traps and a TNT cannon (left out for now), XOR gate, counter, hidden staircase.

## Decisions

| Date | Decision |
|------|----------|
| 2027-01-01 | Released 0.3.0. No tree farm for now, see Ideas. |
| 2027-01-01 | Drafting Table as a picture book (design B of three): groups, a list of names, and one big 3D picture. Your inventory is not shown, only what you have of each material. |
| 2027-01-01 | 22 redstone blueprints. Whole machines get walls with a tidy front and an open back; small parts get no walls. TNT cannon and traps: not for now. |
| 2027-01-01 | A Drawbridge of iron trapdoors instead of a castle gate that goes up: pistons can lift a gate only one block. |
| 2026-12-30 | 0.2.0: moved to Minecraft 26.4.1, together with our other mods. Nothing in the mod itself changed. |
| 2026-12-30 | Public on GitHub, first release 0.1.0. Must work together with PAM and our other mods. |
| 2026-12-29 | Repo created: Fabric, Minecraft 26.2, mod ID `construction_mod` (working name), same stack as PAM and the other mods in `~/dev`. Separate mod: it does not need PAM. |
| 2026-12-29 | Blueprints are items that build a building where you click. They cost something in survival and are free in creative. |
| 2026-12-29 | Pay with materials at a Drafting Table that lists all buildings; a price is at least what the blocks are worth. First building: the Starter Hut. |
| 2026-12-29 | Chosen while building, open to change: a blueprint is used up after one building; the building appears at once; only natural ground and plants are replaced. |
| 2026-12-29 | Blueprints are single use (confirmed). Added: Big House, Farm House, Castle, Restaurant, Well, stone and wooden walls with corners. |
| 2026-12-29 | Buildings work on hills: dig in and add a foundation, up to a limit. Wall pieces slide against each other; corners are small towers that fit any way round, instead of left and right corner pieces. |
| 2026-12-29 | Added gates for both walls, and a Storage Room. "Iron golem chest" was read as the copper golem and its copper chest: that is the golem that sorts chests. |
| 2026-12-29 | Preview: live while you hold a blueprint, instead of two clicks. Pinning it with sneak + right-click gives the "look first, then build" of the two-click idea. |
| 2026-12-29 | All ideas added: 17 blueprints. The portal is not lit, and the anvil and enchanting table are not included (you add them on the marked place), so those steps stay yours. |

## Playtest checklist

Things that are built but not confirmed in the game yet.

- [ ] Drafting Table: is everything easy to find? Is turning the picture fun and clear, also for the castle?
- [ ] Redstone machines: use each one in Survival. Is it clear what to do, from the one line in the table?
- [ ] Redstone parts: put two together (button, Timer, door). Are the green and red wool clear?
- [ ] Farms in a normal world: leave the cane, melon and egg farm alone for a while. Do they fill their chests?
- [ ] Water Elevator: go up, and jump down next to the bubbles. Minecart Station: ride away.
- [ ] Preview: is it clear and smooth, also with the castle? Does pinning feel natural?
- [ ] Creative: take the Starter Hut from the Construction tab and place it. Does it land where you expect?
- [ ] Survival: craft a Drafting Table, pay for the hut, build it. Is the price fair? Too much wood?
- [ ] Try it in a normal world with hills, trees and water. How often is it refused, and is the message clear?
- [ ] Are the hill limits right (4 blocks for a hut, 7 for the castle)? Does the foundation look good?
- [ ] Build a ring of walls with 4 corners. Is it easy to line up? Try it on a hill too.
- [ ] Storage Room: make a copper golem in it and let it sort. Is the room big enough? Does it stay inside?
- [ ] Mine Entrance in a normal world: how often is it refused? Is 20 deep right? Is a hole in the hut floor safe enough?
- [ ] Roads and bridges: do they join where you expect? Cross a real river and a ravine.
- [ ] Pirate Ship in the sea and in a shallow lake: does water get in? Can you climb aboard?
- [ ] Animal Barn: do animals stay in the pens? Library: does a table get level 30? Portal: does it light?
- [ ] Arena, treehouse, lighthouse, windmill: fun enough? What should be in them?
- [ ] Walk through every building: stairs, ladders, doors, beds. What should look better?
- [ ] Is the castle price (1300 cobblestone) fun or too much?
- [ ] Do the crops grow in the Farm House?
- [ ] Two players on LAN: does the other player see the building right away?
- [ ] Dedicated server: a full play session.
