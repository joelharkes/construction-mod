# CLAUDE.md

Working notes for Claude Code on this repo. Keep this file current: update it when the
stack, commands, conventions or key decisions change.

## Project

**Construction Mod** (working name; mod ID `construction_mod`, package `com.constructionmod`), a Fabric mod for Minecraft
Java. It adds **blueprints**: items that build a whole building where you click the ground. In survival you pay to make
a blueprint; in creative you take them from the creative menu.

- Design, open questions, ideas, decisions log and playtest checklist: [DESIGN.md](DESIGN.md). Read it before building a
  feature. Agree on open questions with the user first.
- Status: 0.2.0 is released (30 blueprints). After it, not released: 22 redstone blueprints (52 in total) and the new Drafting Table screen. Not playtested by the user yet.
- Public repo: https://github.com/joelharkes/construction-mod. Everything committed is public: never write names, ages or family details
  (say "the designer"). Private notes go in `CLAUDE.local.md` (git-ignored). Commit per feature/change.
- Must keep working next to our other mods, in any combination and without needing them: see
  [mod-compatibility.md](https://github.com/joelharkes/pam/blob/main/docs/mod-compatibility.md) (locally in `../minecraft-adventure-mod/docs/`).
- Sibling mods with the same stack, useful as working examples of Fabric code (don't edit them from here):
  - `../minecraft-adventure-mod` (PAM): config class, networking, screens, saved data, Modrinth release setup.
  - `../war-mod`: crafting tables with a price list and Craft buttons (`table/`), 3D item previews.
  - `../jurassic-cages` (Jurassic Cages): an item that stores data and acts on right-click (`cage/CageItem`), screenshot tests.

## Workflow

- The user wants **ideas and push-back**, not just execution: propose a design with a recommendation and 2-3 concrete
  questions, let them decide, then build in small steps.
- Record every decision in the DESIGN.md decisions table. Keep "Built", the open questions and the playtest checklist
  current: add what you build, remove what the user confirms.
- The user playtests in the client. Report what was verified (compile, server start, screenshots) and what still needs a
  playtest, with steps to try it.
- Commit per feature/change.

## Code map

- `ConstructionMod`: main entrypoint (runs on server and client), `id(path)` helper, logger.
- `ModContent`: registers every block, item, component, menu and the creative tab.
- `blueprint/Buildings`: the list of buildings and their prices (`Building` record). Its order is the table's order, and the
  place in the list is the menu's button id, so add new ones at the end. `Building.Category` is the group in the table.
- `blueprint/BlueprintItem`: one item for all buildings; the `plan` component (`BlueprintPlan`) says which. `BlueprintItem.of(building)`
  makes the stack. Command: `/give @s construction_mod:blueprint[construction_mod:plan="construction_mod:starter_hut"]`.
- `blueprint/Placement`: where a building goes and whether it fits; changes nothing. **Runs on both sides** (preview and
  server), so keep it free of server-only things. Hills, foundations, sliding and lining up pieces (`Building.Kind`).
- `blueprint/BuildingPlacer`: server; handles the click (`network/BuildPayload`), checks with `Placement`, then builds with
  vanilla `StructureTemplate.placeInWorld` (all or nothing).
- `blueprint/BuildingShape`: the blocks of a structure file. The client reads them from the mod's own jar.
- `client/BlueprintPreview` (what to show, clicks, pinning) and `client/GhostModel` (the faces, made once per building and
  direction, drawn every frame). A click with a blueprint is decided on the client; `BlueprintItem` does nothing on the server.
  Block tags `building_ground` and `building_clears` say what may be replaced.
- `table/`: `DraftingTableBlock`, `DraftingTableMenu` (server takes the price and gives the blueprint), `Cost` (item or tag + count).
- `client/DraftingTableScreen`: drawn by hand, 312 x 234 (the smallest game window is 320 x 240); room for 7 groups and 9 cost parts.
  The menu still has the inventory slots, or the client wouldn't know what you can pay, but the screen doesn't show them.
- `client/BuildingPicture`: the 3D picture in the table ("picture in picture" renderer), draws a `GhostModel`.
- `tools/make_buildings.py`: makes the structure files and prints what the blocks are worth. `tools/make_textures.py`: all PNGs.
- `src/gametest/.../RedstoneTest`: server only, `./gradlew runGameTest` (half a minute, also part of `./gradlew build`): builds every redstone
  blueprint in 4 directions and uses it (levers, buttons, items, mobs). Redstone that works in one direction can fail in another,
  so add a test for each new machine.
- `src/gametest/.../LookTest`: the "robot player" (see Commands): builds in 4 directions, tries refused places and hills,
  compares every building with its file (finds blocks that popped off), joins walls, lets a copper golem sort the Storage Room, buys at the table. Only some parts: `LOOK=roads,mine` in front of the command (names in `runTest`). The whole test takes long: run the parts at the same time, each in its own copy of the project folder (they share `build/run`). Stops with "Check failed: ..." when something is wrong. Add a check and a screenshot for each new thing. After a
  far `tp`, wait before `setblock`: it silently fails in chunks that aren't loaded yet.

## Adding a building

1. A function in `tools/make_buildings.py` (front = highest z; y 0 = floor, or `floor=n` for a part underground; `empty=True` leaves
   the world alone where nothing is set) added to the list at the end, and run it. Or save
   one with a Structure Block. New block types need a line in `worth`.
   Redstone: use the helpers `dust`, `repeater`, `comparator`, `red_torch`, `switch`, `hopper`; `save` joins the dust. A powered block diagonally
   above a piston or dispenser also powers it, and blocks with something in them are placed last (dust on top of them pops off).
2. An entry in `Buildings.java` (size, floor and kind if special, price at least the printed worth) and in `ALL`.
3. `building.construction_mod.<name>` and `<name>.about` (one short line, at most 2 rows in the table) in the lang file, and a row in the DESIGN.md table.
4. Icon: a drawing in `tools/make_textures.py`; running it also makes the item models.
5. `LookTest` tests everything in `Buildings.ALL` by itself; add a `look` for the inside.

## Stack

- Minecraft **26.4.1**, Fabric Loader 0.20.1 (mod accepts >=0.19.5), Fabric API 0.170.1+26.4.1
- Loom 1.20.2 (`net.fabricmc.fabric-loom` plugin), Gradle 9.9 wrapper, Java 25
- Minecraft is **unobfuscated since 26.1**: Mojang names, no Yarn/mappings.
  Note the 1.21.11+ renames: `Identifier` (not ResourceLocation), `ResourceKey.identifier()`.
- Split client/main source sets (`src/main` runs on both sides, `src/client` only on the client).

## Commands

- `./gradlew build`: compile + jar in `build/libs/`
- `./gradlew runClient`: dev client (logs in as `Builder`, a fixed name so the test world keeps the player's stuff)
- **VS Code: Ctrl+F5** runs "Minecraft Client" (needs the Java Extension Pack, recommended in `.vscode/extensions.json`).
  `.vscode/launch.json` has `"preLaunchTask": "Build mod"` (`.vscode/tasks.json`: Gradle `classes clientClasses
  syncVscodeResources`; the sync overwrites the Java extension's stale `bin/` resources), `${workspaceFolder}` paths and
  no `projectName`. Re-running `./gradlew vscode` overwrites launch.json: redo these edits afterwards.
  The first Ctrl+F5 needs `./gradlew build` (or `./gradlew vscode`) to have run once, so `.gradle/loom-cache/launch.cfg` exists.
- `./gradlew runServer --args="--nogui"`: dev server (run dir `run/`; accept `run/eula.txt` the first time)
- Look up vanilla signatures with javap against
  `~/.gradle/caches/fabric-loom/minecraftMaven/net/minecraft/minecraft-common-deobf/26.4.1/minecraft-common-deobf-26.4.1.jar`
  (client-only classes: `minecraft-clientonly-deobf`). Vanilla JSON (recipes, loot tables, lang) can be unzipped from it.
- Decompiled sources: `./gradlew genSources`, then the `-sources.jar` under `.gradle/loom-cache/minecraftMaven/`.
- **Seeing the game (screenshots):** `./gradlew runClientGameTest` starts a real client (needs the desktop display),
  runs `src/gametest/.../LookTest` and saves PNGs to `build/run/clientGameTest/screenshots/` (Read them to look).
  Takes several minutes: run it in the background, with `vblank_mode=0` in front (a hidden window is slowed down a lot by vsync).
- `Failed to exec spawn helper` when Gradle starts Java (e.g. after a JDK update): `./gradlew --stop`, then retry.
- Server smoke test after mixin changes: start `runServer` in the background, wait for `Done (` in the log, check
  for ERROR/Mixin lines, then stop it (`pkill -f KnotServer`; check with `ps -eo pid,args | grep devlaunchinjector`).

## Release

- Bump `version` in `gradle.properties`, add a `## X.Y.Z` section on top of `CHANGELOG.md` (for players, simple English), commit,
  and push the tag `vX.Y.Z`: `.github/workflows/release.yml` makes the GitHub release. Ask the user before pushing a tag.
- `release_channel` is alpha, beta or release. Not on Modrinth yet: that needs a project there, its id in `modrinth_project_id` and the
  repo secret `MODRINTH_TOKEN`.
- `install.sh` and `install.ps1` install the newest GitHub release. They read `minecraft_version` and `fabric_api_version` from
  `gradle.properties` at the tag and need the jar name `<mod id>-<version>.jar`. Change both together. Same scripts as in PAM.
- Screenshots for the README are in `docs/screenshots/` (JPG, quality 88).

## Conventions

- Must work in multiplayer (LAN/server): game logic on the server, client only shows things. Never trust the client for
  what gets built, where, or whether it was paid for.
- Placing a building changes many blocks at once: check the whole area first, then build all of it or nothing. See
  "Risks" in DESIGN.md (chests, protection, world height, unloaded chunks, lag).
- Prefer data-driven JSON (recipes, loot tables, tags, structure files) and Fabric API events over mixins. There is no
  mixin config yet: add `construction_mod.mixins.json` and list it in `fabric.mod.json` when one is needed.
- All player-facing text goes through `src/main/resources/assets/construction_mod/lang/en_us.json`, in simple English
  (kids play this).
- Balance numbers in one place (a config class once there are several), not scattered.
- Textures: 16x16 PNGs made with Python/PIL (installed), scripts in `tools/`.
- Tabs for indentation.
- Git identity is set repo-locally.
