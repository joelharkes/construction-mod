<p align="center">
  <img src="src/main/resources/assets/construction_mod/icon.png" width="128" alt="Construction Mod icon">
</p>

<h1 align="center">Construction Mod</h1>

<p align="center"><b>One click, one castle.</b><br>
A Fabric mod for Minecraft 26.4.1 with blueprints that build a whole building where you click.</p>

---

A **blueprint** is an item for one building. Hold it to see the building in your world, right-click, and it's there. In Survival you
pay for it with materials, in Creative it's free.

![Castle](docs/screenshots/castle.jpg)

> **Alpha:** this is an early version. Expect rough edges and balance changes.

## How to play

1. Craft a **Drafting Table**: 3 paper on top; planks, a crafting table, planks in the middle; planks in the two bottom corners.
2. Right-click it, pick a building and pay with materials. Any wood and any wool color will do.
3. Hold the blueprint and point at the ground: **green fits, red doesn't**. Right-click to build it.
4. Want to look around first? Sneak + right-click holds the preview still.

It's all or nothing: a building never goes over chests or other buildings, and a blueprint that doesn't fit isn't used up. Small
hills are fine: the building digs in, or gets a foundation.

![Preview](docs/screenshots/preview.jpg)
![Drafting Table](docs/screenshots/drafting_table.jpg)

## The buildings

- **Homes:** Starter Hut, Big House, Farm House, Treehouse
- **Work:** Storage Room (made for a copper golem that sorts your chests), Mine Entrance, Animal Barn, Greenhouse, Smithy,
  Enchanting Library, Windmill, Restaurant, Well
- **Adventure:** Castle, Arena, Watchtower, Lighthouse, Nether Portal Shrine, Pirate Ship (point at water)
- **Walls:** stone and wooden walls, each with a corner and a gate. Stand outside and click the ground right beside the end of a
  wall: the next piece slides against it.
- **Roads:** road, corners, crossing and bridge. Point at the end of a road and the next piece joins it.

- **Redstone Machines:** Automatic Door, Piston Door, Drawbridge, Secret Code Door, farms for sugar cane, melons, eggs and wheat,
  Super Smelter, Item Sorter, Water Elevator, Night Light, Target Range, Minecart Station. Tidy in front, open at the back so you
  can see how they work.
- **Redstone Parts:** Timer, Blinker, On/Off Button, Memory, NOT, AND and OR gates, Signal Lift. Build your own machines with them:
  the signal goes in on the green wool and comes out on the red wool.

![Castle yard](docs/screenshots/castle_yard.jpg)
![Pirate Ship](docs/screenshots/pirate_ship.jpg)
![Storage Room](docs/screenshots/storage_room.jpg)
![Item Sorter, from the back](docs/screenshots/item_sorter.jpg)
![Arena](docs/screenshots/arena.jpg)
![Lighthouse](docs/screenshots/lighthouse.jpg)

## Known limitations

- There is no undo: to remove a building you break it.
- Spawn protection is respected, but land-claim mods haven't been tested.

## Installation

1. Install [Fabric Loader](https://fabricmc.net/use/) for Minecraft **26.4.1**.
2. Download [Fabric API](https://modrinth.com/mod/fabric-api).
3. Download Construction Mod from the [releases page](https://github.com/joelharkes/construction-mod/releases).
4. Put both jars in your `mods` folder.

Or let a script do steps 2 to 4. It puts the latest Construction Mod and the right Fabric API in your `mods` folder, and running it
again updates Construction Mod. Open a terminal and paste:

- **Windows** (PowerShell): `irm https://raw.githubusercontent.com/joelharkes/construction-mod/main/install.ps1 | iex`
- **Linux and macOS**: `curl -fsSL https://raw.githubusercontent.com/joelharkes/construction-mod/main/install.sh | bash`

For a server or another launcher, set `CONSTRUCTION_MOD_MODS_DIR` to its mods folder first.

Construction Mod is needed **on both the client and the server**.

## Works well with

These mods are made to run together, in any combination (use versions for the same Minecraft version):

- [PAM: Progressive Adventure Mod](https://github.com/joelharkes/pam): start weak, grow strong: hearts, skills, perks and a bestiary
- [Jurassic Cages](https://github.com/joelharkes/jurassic-cages): prehistoric animals, and cages to catch them
- [War Mod](https://github.com/joelharkes/war-mod): guns, bombs, a tank and a missile truck

## Feedback and ideas

Found a bug or have an idea? [Open an issue](https://github.com/joelharkes/construction-mod/issues/new/choose).
See [CONTRIBUTING.md](CONTRIBUTING.md) if you want to help with code.

## License

[MIT](LICENSE)
