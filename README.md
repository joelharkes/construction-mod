# Construction Mod

A Minecraft (Fabric, 26.2) mod that adds **blueprints**: items that build a whole building where you click.

- Survival: you pay to make a blueprint.
- Creative: take blueprints straight from the creative menu.

## How to play

1. Craft a **Drafting Table**: 3 paper on top, planks / crafting table / planks in the middle, planks in the two bottom corners.
2. Right-click it, pick a building and pay with materials.
3. Hold the blueprint and point at the ground: you see the building. Green fits, red doesn't. Right-click to build it.
   Small hills are fine.
4. Want to look around first? Sneak + right-click holds the preview still.

Buildings: Starter Hut, Big House, Farm House, Castle, Restaurant, Well, Storage Room (made for a copper golem that sorts your
chests), Mine Entrance, Animal Barn, Greenhouse, Enchanting Library, Smithy, Nether Portal Shrine, Treehouse, Pirate Ship (point at
water), Lighthouse, Windmill, Watchtower and Arena.

**Roads and bridges:** Road, corners, crossing and Bridge. Point at the end of a road and the next piece joins it.

**Walls:** Stone Wall and Wooden Wall, each with a corner and a gate. Stand outside and click the ground right beside the end of a
wall: the next piece slides against it.

What's next is in [DESIGN.md](DESIGN.md).

## Development

Needs Java 25.

- Play in dev: VS Code **Ctrl+F5**, or `./gradlew runClient`
- Build: `./gradlew build` (jar in `build/libs/`)
