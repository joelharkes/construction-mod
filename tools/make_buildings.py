"""
Makes the building files (vanilla structure .nbt) and prints what each one is worth in materials, so the price in
Buildings.java can be at least that much (else players could build, break and sell for profit).
Run from the project folder:  python3 -I tools/make_buildings.py

Every building: x = width, y = up, z = depth. y 0 is the floor and sits in the ground. The door is in the middle of the
front, and the front is the highest z (south).
"""
import gzip
import math
import struct
from collections import Counter
from fractions import Fraction
from pathlib import Path

OUT = Path("src/main/resources/data/construction_mod/structure")
DATA_VERSION = 4903  # Minecraft 26.2


# --- A tiny NBT writer: int, str, list and dict are all a structure file needs ---
def tag_id(v):
    return {int: 3, str: 8, list: 9, dict: 10}[type(v)]


def text(s):
    data = s.encode()
    return struct.pack(">H", len(data)) + data


def payload(v):
    if isinstance(v, int):
        return struct.pack(">i", v)
    if isinstance(v, str):
        return text(v)
    if isinstance(v, list):
        return struct.pack(">bi", tag_id(v[0]) if v else 0, len(v)) + b"".join(payload(x) for x in v)
    return b"".join(struct.pack(">b", tag_id(x)) + text(k) + payload(x) for k, x in v.items()) + b"\0"


class Building:
    def __init__(self, name, width, height, depth):
        self.name = name
        self.size = (width, height, depth)
        # Air everywhere, so grass and flowers inside are cleared
        self.blocks = {(x, y, z): ("air", ()) for y in range(height) for z in range(depth) for x in range(width)}

    def set(self, x, y, z, block, **props):
        assert (x, y, z) in self.blocks, (x, y, z)
        self.blocks[x, y, z] = (block, tuple(sorted(props.items())))

    def fill(self, x0, y0, z0, x1, y1, z1, block, **props):
        for x in range(x0, x1 + 1):
            for y in range(y0, y1 + 1):
                for z in range(z0, z1 + 1):
                    self.set(x, y, z, block, **props)

    def ring(self, x0, y0, z0, x1, y1, z1, block, **props):
        """Four walls."""
        self.fill(x0, y0, z0, x1, y1, z0, block, **props)
        self.fill(x0, y0, z1, x1, y1, z1, block, **props)
        self.fill(x0, y0, z0, x0, y1, z1, block, **props)
        self.fill(x1, y0, z0, x1, y1, z1, block, **props)

    def corners(self, x0, y0, z0, x1, y1, z1, block, **props):
        for x in (x0, x1):
            for z in (z0, z1):
                self.fill(x, y0, z, x, y1, z, block, **props)

    # Panes, bars and fences are joined to their neighbours by the game when the building is placed
    def panes(self, *positions):
        for pos in positions:
            self.set(*pos, "glass_pane")

    def stairs(self, x, y, z, block, facing, half="bottom"):
        """facing = the high side."""
        self.set(x, y, z, block, facing=facing, half=half, shape="straight", waterlogged="false")

    def slab(self, x, y, z, block, kind="bottom"):
        self.set(x, y, z, block, type=kind, waterlogged="false")

    def door(self, x, y, z, facing, wood="oak", hinge="left"):
        """facing = where you look when you walk in."""
        for dy, half in ((0, "lower"), (1, "upper")):
            self.set(x, y + dy, z, wood + "_door", facing=facing, half=half, hinge=hinge, open="false", powered="false")

    def bed(self, x, y, z, color="white"):
        """Head at z, foot at z + 1."""
        self.set(x, y, z, color + "_bed", facing="north", part="head", occupied="false")
        self.set(x, y, z + 1, color + "_bed", facing="north", part="foot", occupied="false")

    def chest(self, x, y, z, facing):
        self.set(x, y, z, "chest", facing=facing, type="single", waterlogged="false")

    def double_chest(self, x, y, z, facing):
        """(x, z) = the left half, for someone standing in front of it."""
        dx, dz = {"south": (1, 0), "north": (-1, 0), "east": (0, -1), "west": (0, 1)}[facing]
        # The game's names are the other way round: seen from the chest itself
        self.set(x, y, z, "chest", facing=facing, type="right", waterlogged="false")
        self.set(x + dx, y, z + dz, "chest", facing=facing, type="left", waterlogged="false")

    def torch(self, x, y, z, facing):
        """On a wall; facing = away from that wall."""
        self.set(x, y, z, "wall_torch", facing=facing)

    def lantern(self, x, y, z):
        """Hangs from the block above."""
        self.set(x, y, z, "lantern", hanging="true", waterlogged="false")

    def ladder(self, x, y0, y1, z, facing):
        """facing = away from the wall it hangs on."""
        for y in range(y0, y1 + 1):
            self.set(x, y, z, "ladder", facing=facing, waterlogged="false")

    def table(self, x, y, z, wood="oak"):
        self.set(x, y, z, wood + "_fence")
        self.set(x, y + 1, z, wood + "_pressure_plate", powered="false")

    def roof_x(self, x0, x1, y, z0, z1, stairs, ridge, slab, gable):
        """Pointed roof going up from the left and right (odd width), with the front and back filled in."""
        steps = (x1 - x0) // 2
        mid = x0 + steps
        for z in range(z0, z1 + 1):
            for i in range(steps):
                self.stairs(x0 + i, y + i, z, stairs, "east")
                self.stairs(x1 - i, y + i, z, stairs, "west")
                if z in (z0, z1):
                    self.fill(x0 + i + 1, y + i, z, x1 - i - 1, y + i, z, gable)
            self.set(mid, y + steps - 1, z, ridge)
            self.slab(mid, y + steps, z, slab)

    def roof_z(self, x0, x1, y, z0, z1, stairs, ridge, slab, gable):
        """Pointed roof going up from the front and back (odd depth), with the sides filled in."""
        steps = (z1 - z0) // 2
        mid = z0 + steps
        for x in range(x0, x1 + 1):
            for i in range(steps):
                self.stairs(x, y + i, z0 + i, stairs, "south")
                self.stairs(x, y + i, z1 - i, stairs, "north")
                if x in (x0, x1):
                    self.fill(x, y + i, z0 + i + 1, x, y + i, z1 - i - 1, gable)
            self.set(x, y + steps - 1, mid, ridge)
            self.slab(x, y + steps, mid, slab)

    def save(self):
        palette = sorted(set(self.blocks.values()))
        states = [{"Name": "minecraft:" + b, **({"Properties": dict(p)} if p else {})} for b, p in palette]
        index = {b: i for i, b in enumerate(palette)}
        blocks = [{"pos": list(pos), "state": index[b]} for pos, b in self.blocks.items()]
        root = {"DataVersion": DATA_VERSION, "size": list(self.size), "palette": states, "blocks": blocks, "entities": []}
        OUT.mkdir(parents=True, exist_ok=True)
        data = b"\x0a" + text("") + payload(root)
        (OUT / f"{self.name}.nbt").write_bytes(gzip.compress(data, mtime=0))
        self.print_worth()

    def print_worth(self):
        # Two-block things count once
        count = Counter(b for b, p in self.blocks.values() if ("half", "upper") not in p and ("part", "head") not in p)
        total = Counter()
        for block, n in count.items():
            for material, amount in worth(block).items():
                total[material] += Fraction(amount) * n
        total["logs"] += total.pop("planks", 0) / 4
        costs = {m: math.ceil(total[m]) for m in MATERIALS if total[m] > 0}
        width, height, depth = self.size
        print(f"{self.name}: {width}, {depth}, {height} |", ", ".join(f"{m} {n}" for m, n in costs.items()),
              f"| {sum(math.ceil(n / 64) for n in costs.values())} inventory slots")


MATERIALS = ("logs", "cobblestone", "coal", "glass", "wool", "iron", "copper", "wheat", "seeds")
WOODS = ("oak", "spruce")


def worth(block):
    """What it takes to craft one block. Stone bricks: a coal smelts 8 stone."""
    f = Fraction
    for wood in WOODS:
        for start in (wood, "stripped_" + wood):
            if block.startswith(start + "_"):
                return {
                    "log": {"logs": 1}, "planks": {"planks": 1}, "stairs": {"planks": f(3, 2)}, "slab": {"planks": f(1, 2)},
                    "fence": {"planks": f(5, 3)}, "fence_gate": {"planks": 4}, "door": {"planks": 2},
                    "pressure_plate": {"planks": 2}, "trapdoor": {"planks": 3},
                }[block[len(start) + 1:]]
    if block.startswith("stone_brick"):
        n = f(1, 2) if block.endswith("slab") else 1
        return {"cobblestone": n, "coal": f(n) / 8}
    if block.endswith("_bed"):
        return {"wool": 3, "planks": 3}
    if block.endswith("_wool"):
        return {"wool": 1}
    if block.endswith("_carpet"):
        return {"wool": f(2, 3)}
    return {
        "air": {}, "water": {}, "grass_block": {}, "dirt": {}, "dirt_path": {}, "farmland": {},
        "cobblestone": {"cobblestone": 1}, "cobblestone_stairs": {"cobblestone": 1}, "cobblestone_wall": {"cobblestone": 1},
        "furnace": {"cobblestone": 8}, "smoker": {"cobblestone": 8, "logs": 4},
        "campfire": {"logs": 3, "coal": 2, "planks": f(3, 2)},
        "glass_pane": {"glass": f(6, 16)}, "iron_bars": {"iron": f(6, 16)}, "cauldron": {"iron": 7},
        "wall_torch": {"coal": f(1, 4), "planks": f(1, 8)}, "torch": {"coal": f(1, 4), "planks": f(1, 8)},
        "lantern": {"iron": f(8, 9), "coal": f(1, 4), "planks": f(1, 8)},
        "chest": {"planks": 8}, "copper_chest": {"copper": 8, "planks": 8}, "barrel": {"planks": 7}, "crafting_table": {"planks": 4}, "composter": {"planks": f(7, 2)},
        "ladder": {"planks": f(7, 6)}, "hay_block": {"wheat": 9}, "wheat": {"seeds": 1},
    }[block]


def starter_hut():
    b = Building("starter_hut", 7, 8, 7)
    b.fill(0, 0, 0, 6, 0, 6, "oak_planks")
    b.ring(0, 0, 0, 6, 0, 6, "cobblestone")
    b.ring(0, 1, 0, 6, 3, 6, "oak_planks")
    b.corners(0, 1, 0, 6, 3, 6, "oak_log", axis="y")
    b.roof_x(0, 6, 4, 0, 6, "oak_stairs", "oak_planks", "oak_slab", "oak_planks")
    b.panes((1, 2, 6), (5, 2, 6), (3, 2, 0), (3, 5, 0), (3, 5, 6), *[(x, 2, z) for x in (0, 6) for z in (2, 3, 4)])
    b.door(3, 1, 6, "north")
    b.bed(1, 1, 1)
    b.set(5, 1, 1, "crafting_table")
    b.chest(5, 1, 2, "west")
    b.torch(3, 3, 1, "south")
    b.torch(3, 3, 5, "north")
    b.save()


def big_house():
    b = Building("big_house", 13, 15, 11)
    b.fill(0, 0, 0, 12, 0, 10, "oak_planks")
    b.ring(0, 0, 0, 12, 0, 10, "cobblestone")
    # Ground floor in stone, a beam, then the upper floor in wood
    b.ring(0, 1, 0, 12, 4, 10, "stone_bricks")
    b.fill(1, 5, 1, 11, 5, 9, "oak_planks")
    b.fill(0, 5, 0, 12, 5, 0, "spruce_log", axis="x")
    b.fill(0, 5, 10, 12, 5, 10, "spruce_log", axis="x")
    b.fill(0, 5, 1, 0, 5, 9, "spruce_log", axis="z")
    b.fill(12, 5, 1, 12, 5, 9, "spruce_log", axis="z")
    b.ring(0, 6, 0, 12, 8, 10, "oak_planks")
    b.corners(0, 1, 0, 12, 8, 10, "spruce_log", axis="y")
    b.roof_z(0, 12, 9, 0, 10, "spruce_stairs", "spruce_planks", "spruce_slab", "oak_planks")
    for y in (2, 3):
        b.panes(*[(x, y, 10) for x in (2, 3, 9, 10)], *[(x, y, z) for x in (0, 12) for z in (3, 7)], (9, y, 0))
    b.panes(*[(x, 7, 10) for x in (2, 3, 6, 9, 10)], *[(x, 7, z) for x in (0, 12) for z in (3, 7)], (3, 7, 0), (9, 7, 0),
            (0, 11, 5), (12, 11, 5))
    b.door(6, 1, 10, "north", "spruce")
    # Stairs up along the back wall, with a railing around the hole
    b.fill(3, 5, 1, 5, 5, 1, "air")
    for i in range(5):
        b.stairs(2 + i, 1 + i, 1, "oak_stairs", "east")
    b.set(2, 6, 1, "oak_fence")
    b.fill(2, 6, 2, 5, 6, 2, "oak_fence")
    # Kitchen on the right, a table with chairs on the left
    b.set(11, 1, 1, "crafting_table")
    b.set(11, 1, 2, "furnace", facing="west", lit="false")
    b.set(11, 1, 3, "smoker", facing="west", lit="false")
    b.chest(11, 1, 4, "west")
    b.set(11, 1, 5, "barrel", facing="up", open="false")
    b.table(3, 1, 6)
    b.stairs(2, 1, 6, "oak_stairs", "west")
    b.stairs(4, 1, 6, "oak_stairs", "east")
    b.lantern(3, 4, 6)
    b.lantern(9, 4, 4)
    # Bedroom
    b.bed(8, 6, 1, "blue")
    b.bed(10, 6, 1, "red")
    b.chest(9, 6, 1, "south")
    b.chest(1, 6, 8, "east")
    b.torch(1, 8, 5, "east")
    b.torch(11, 8, 5, "west")
    b.torch(6, 8, 1, "south")
    b.torch(4, 8, 9, "north")
    b.save()


def farm_house():
    b = Building("farm_house", 17, 9, 12)
    b.fill(0, 0, 0, 16, 0, 11, "grass_block", snowy="false")
    # The house, in the middle at the back
    b.fill(4, 0, 0, 12, 0, 6, "oak_planks")
    b.ring(4, 0, 0, 12, 0, 6, "cobblestone")
    b.ring(4, 1, 0, 12, 1, 6, "cobblestone")
    b.ring(4, 2, 0, 12, 3, 6, "oak_planks")
    b.corners(4, 1, 0, 12, 3, 6, "spruce_log", axis="y")
    b.roof_x(4, 12, 4, 0, 6, "spruce_stairs", "spruce_planks", "spruce_slab", "oak_planks")
    b.panes(*[(x, 2, 6) for x in (6, 10)], (8, 5, 6), (8, 5, 0), (8, 2, 0), *[(x, 2, z) for x in (4, 12) for z in (2, 4)])
    b.door(8, 1, 6, "north", "spruce")
    b.bed(5, 1, 1, "yellow")
    b.bed(7, 1, 1, "yellow")
    b.chest(6, 1, 1, "south")
    b.set(11, 1, 1, "crafting_table")
    b.set(11, 1, 2, "furnace", facing="west", lit="false")
    b.set(11, 1, 3, "barrel", facing="up", open="false")
    b.table(10, 1, 5)
    b.stairs(11, 1, 5, "oak_stairs", "east")
    b.torch(8, 3, 1, "south")
    b.torch(8, 3, 5, "north")
    # Two fields with water, and a path between them
    for x0, water in ((1, 3), (10, 13)):
        for x in range(x0, x0 + 6):
            for z in range(7, 11):
                b.set(x, 0, z, "farmland", moisture="7")
                b.set(x, 1, z, "wheat", age="0")
        b.set(water, 0, 8, "water", level="0")
        b.set(water, 1, 8, "air")
    b.fill(8, 0, 7, 8, 0, 11, "dirt_path")
    # Fence all around, with a gate
    b.fill(0, 1, 11, 16, 1, 11, "oak_fence")
    for x in (0, 16):
        b.fill(x, 1, 0, x, 1, 11, "oak_fence")
    b.fill(0, 1, 0, 3, 1, 0, "oak_fence")
    b.fill(13, 1, 0, 16, 1, 0, "oak_fence")
    b.set(8, 1, 11, "oak_fence_gate", facing="north", in_wall="false", open="false", powered="false")
    for x in (0, 7, 9, 16):
        b.set(x, 2, 11, "torch")
    # Hay on the left, an animal pen on the right
    # Grass under a full block turns into dirt
    for x, z in ((1, 1), (2, 1), (1, 2), (3, 4)):
        b.set(x, 0, z, "dirt")
    b.set(1, 1, 1, "hay_block", axis="y")
    b.set(2, 1, 1, "hay_block", axis="x")
    b.set(1, 2, 1, "hay_block", axis="x")
    b.set(1, 1, 2, "hay_block", axis="z")
    b.set(3, 1, 4, "composter", level="0")
    b.fill(13, 1, 6, 15, 1, 6, "oak_fence")
    b.set(14, 1, 6, "oak_fence_gate", facing="north", in_wall="false", open="false", powered="false")
    b.set(16, 2, 0, "torch")
    b.set(0, 2, 0, "torch")
    b.save()


def restaurant():
    b = Building("restaurant", 13, 9, 12)
    b.fill(0, 0, 0, 12, 0, 11, "stone_bricks")
    for x in range(1, 12):
        for z in range(1, 8):
            b.set(x, 0, z, "oak_planks" if (x + z) % 2 else "spruce_planks")
    b.ring(0, 1, 0, 12, 1, 8, "stone_bricks")
    b.ring(0, 2, 0, 12, 4, 8, "oak_planks")
    b.corners(0, 1, 0, 12, 4, 8, "spruce_log", axis="y")
    b.fill(0, 5, 0, 12, 5, 8, "spruce_planks")
    for x in range(13):
        for z in range(9):
            if x in (0, 12) or z in (0, 8):
                b.slab(x, 6, z, "spruce_slab")
    b.door(6, 1, 8, "north", "spruce")
    for y in (2, 3):
        b.panes(*[(x, y, 8) for x in (2, 3, 4, 8, 9, 10)], *[(x, y, z) for x in (0, 12) for z in (5, 6)])
    # Kitchen behind a counter
    b.fill(1, 1, 3, 9, 1, 3, "stripped_spruce_log", axis="x")
    for x, block in ((2, "smoker"), (3, "smoker"), (4, "furnace")):
        b.set(x, 1, 1, block, facing="south", lit="false")
    b.set(1, 1, 1, "barrel", facing="up", open="false")
    b.set(5, 1, 1, "crafting_table")
    b.set(6, 1, 1, "cauldron")
    b.chest(8, 1, 1, "south")
    b.chest(10, 1, 1, "south")
    # Tables inside and on the terrace
    for x in (3, 9):
        for z in (5, 7, 10):
            b.table(x, 1, z)
            b.stairs(x - 1, 1, z, "spruce_stairs", "west")
            b.stairs(x + 1, 1, z, "spruce_stairs", "east")
    b.lantern(3, 4, 6)
    b.lantern(9, 4, 6)
    b.lantern(6, 4, 2)
    # Red and white awning
    for x in range(13):
        for z in (9, 10):
            b.set(x, 4, z, "white_wool" if x % 2 else "red_wool")
    for x in (0, 12):
        b.fill(x, 1, 10, x, 3, 10, "spruce_fence")
    b.lantern(1, 3, 9)
    b.lantern(11, 3, 9)
    # Chimney that smokes
    b.fill(2, 6, 1, 2, 7, 1, "cobblestone")
    b.set(2, 8, 1, "campfire", facing="north", lit="true", signal_fire="false", waterlogged="false")
    b.save()


def well():
    b = Building("well", 4, 6, 4)
    b.fill(0, 0, 0, 3, 0, 3, "cobblestone")
    b.fill(1, 0, 1, 2, 0, 2, "water", level="0")
    b.ring(0, 1, 0, 3, 1, 3, "cobblestone")
    b.corners(0, 2, 0, 3, 3, 3, "oak_fence")
    b.ring(0, 4, 0, 3, 4, 3, "spruce_planks")
    for x in range(4):
        b.stairs(x, 4, 0, "spruce_stairs", "south")
        b.stairs(x, 4, 3, "spruce_stairs", "north")
    b.fill(0, 4, 1, 3, 4, 2, "spruce_planks")
    for x in range(4):
        b.slab(x, 5, 1, "spruce_slab")
        b.slab(x, 5, 2, "spruce_slab")
    b.lantern(1, 3, 1)
    b.save()


class Tower:
    """A 5x5 castle tower. u and v count inward from the outer corner, so all four corners share one design."""

    def __init__(self, b, size, right, front):
        self.b, self.size, self.right, self.front = b, size, right, front

    def at(self, u, v):
        return self.size - 1 - u if self.right else u, self.size - 1 - v if self.front else v

    def set(self, u, y, v, block, **props):
        x, z = self.at(u, v)
        self.b.set(x, y, z, block, **props)

    def build(self):
        outward_x, inward_x = ("east", "west") if self.right else ("west", "east")
        outward_z = "south" if self.front else "north"
        for u in range(5):
            for v in range(5):
                edge = u in (0, 4) or v in (0, 4)
                self.set(u, 0, v, "cobblestone")
                if edge:
                    for y in range(1, 8):
                        self.set(u, y, v, "cobblestone" if y == 1 else "stone_bricks")
                else:
                    self.set(u, 4, v, "oak_planks")
                self.set(u, 8, v, "stone_bricks")
                if edge and (u + v) % 2 == 0:
                    self.set(u, 9, v, "stone_bricks")
        # Openings to the walkways on the walls, and a door to the yard
        for y in (5, 6):
            self.set(4, y, 2, "air")
            self.set(2, y, 4, "air")
        x, z = self.at(2, 4)
        self.b.door(x, 1, z, outward_z, "spruce")
        x, z = self.at(1, 2)
        self.b.ladder(x, 1, 8, z, inward_x)
        self.set(0, 6, 3, "iron_bars")
        self.set(3, 6, 0, "iron_bars")
        for y in (2, 6):
            self.set(3, y, 1, "wall_torch", facing=outward_x)
        self.set(2, 9, 2, "torch")


def castle():
    s = 21
    b = Building("castle", s, 13, s)
    b.fill(0, 0, 0, 20, 0, 20, "grass_block", snowy="false")
    # Outer walls one block back from the towers, with a walkway behind the top
    b.ring(1, 0, 1, 19, 0, 19, "cobblestone")
    b.ring(1, 1, 1, 19, 1, 19, "cobblestone")
    b.ring(1, 2, 1, 19, 5, 19, "stone_bricks")
    for i in range(5, 16):
        for x, z in ((i, 2), (i, 18), (2, i), (18, i)):
            b.slab(x, 4, z, "stone_brick_slab", "top")
        if i % 2:
            for x, z in ((i, 1), (i, 19), (1, i), (19, i)):
                b.set(x, 6, z, "stone_bricks")
    for right in (False, True):
        for front in (False, True):
            Tower(b, s, right, front).build()
    # Gate, with the bars pulled up
    b.fill(9, 1, 19, 11, 3, 19, "air")
    b.fill(9, 4, 19, 11, 4, 19, "iron_bars")
    for x in (9, 10, 11):
        b.set(x, 1, 19, "spruce_fence_gate", facing="north", in_wall="false", open="false", powered="false")
    b.fill(9, 0, 10, 11, 0, 20, "cobblestone")
    # Torches around the yard
    for i in (7, 13):
        b.torch(i, 3, 18, "north")
        b.torch(2, 3, i, "east")
        b.torch(18, 3, i, "west")
    b.torch(10, 3, 2, "south")
    # The keep: a throne room
    b.fill(6, 0, 3, 14, 0, 9, "oak_planks")
    b.ring(6, 0, 3, 14, 0, 9, "cobblestone")
    b.ring(6, 1, 3, 14, 6, 9, "stone_bricks")
    b.fill(6, 7, 3, 14, 7, 9, "stone_bricks")
    for x in range(6, 15):
        for z in range(3, 10):
            if (x in (6, 14) or z in (3, 9)) and (x + z) % 2:
                b.set(x, 8, z, "stone_bricks")
    for y in (3, 4):
        b.panes(*[(x, y, z) for x in (6, 14) for z in (5, 7)], (8, y, 9), (12, y, 9))
    b.door(10, 1, 9, "north", "spruce")
    b.fill(10, 1, 5, 10, 1, 8, "red_carpet")
    b.stairs(10, 1, 4, "stone_brick_stairs", "north")
    b.set(9, 1, 4, "red_wool")
    b.set(11, 1, 4, "red_wool")
    b.chest(7, 1, 4, "south")
    b.chest(13, 1, 4, "south")
    b.bed(7, 1, 7, "red")
    b.set(13, 1, 8, "crafting_table")
    b.set(13, 1, 7, "furnace", facing="west", lit="false")
    b.lantern(8, 6, 6)
    b.lantern(12, 6, 6)
    # Flag
    b.fill(10, 8, 6, 10, 12, 6, "spruce_fence")
    b.fill(11, 11, 6, 13, 12, 6, "red_wool")
    b.set(8, 8, 6, "torch")
    b.save()


def storage_room():
    b = Building("storage_room", 13, 11, 11)
    b.fill(0, 0, 0, 12, 0, 10, "spruce_planks")
    b.ring(0, 0, 0, 12, 0, 10, "cobblestone")
    b.ring(0, 1, 0, 12, 1, 10, "cobblestone")
    b.ring(0, 2, 0, 12, 4, 10, "oak_planks")
    b.corners(0, 1, 0, 12, 4, 10, "spruce_log", axis="y")
    b.roof_z(0, 12, 5, 0, 10, "spruce_stairs", "spruce_planks", "spruce_slab", "oak_planks")
    # Double chests, 3 high, with posts between them. A copper golem on the floor reaches the lowest 2 rows.
    for y in (1, 2, 3):
        for x in (1, 4, 7, 10):
            b.double_chest(x, y, 1, "south")
        for z in (3, 6):
            b.double_chest(1, y, z + 1, "east")
            b.double_chest(11, y, z, "west")
    for x in (3, 6, 9):
        b.fill(x, 1, 1, x, 4, 1, "spruce_log", axis="y")
    for x in (1, 11):
        b.fill(x, 1, 5, x, 4, 5, "spruce_log", axis="y")
    # The copper chest a copper golem takes things from, and marked places for two more
    b.fill(3, 0, 5, 9, 0, 5, "stone_bricks")
    b.set(6, 1, 5, "copper_chest", facing="south", type="single", waterlogged="false")
    b.set(11, 1, 9, "crafting_table")
    # Beams with lanterns
    for x in (3, 9):
        b.fill(x, 5, 1, x, 5, 9, "spruce_log", axis="z")
        b.lantern(x, 4, 4)
        b.lantern(x, 4, 7)
    b.door(6, 1, 10, "north", "spruce")
    for y in (2, 3):
        b.panes(*[(x, y, 10) for x in (2, 3, 9, 10)])
    b.panes((0, 7, 5), (12, 7, 5))
    b.save()


# --- Wall pieces. The front is the outside. The walls are an even 8 long, so the pattern on top goes on in the next piece.
# Corners are little towers whose front lines up with the front of the walls; walls can go on from both sides or the back.

def stone_wall():
    b = Building("stone_wall", 8, 6, 2)
    b.fill(0, 0, 0, 7, 1, 1, "cobblestone")
    b.fill(0, 2, 0, 7, 3, 1, "stone_bricks")
    b.fill(0, 4, 1, 7, 4, 1, "stone_bricks")
    for x in range(0, 8, 2):
        b.set(x, 5, 1, "stone_bricks")
    b.save()


def stone_wall_corner():
    b = Building("stone_wall_corner", 5, 8, 5)
    b.fill(0, 0, 0, 4, 0, 4, "cobblestone")
    b.ring(0, 1, 0, 4, 1, 4, "cobblestone")
    b.ring(0, 2, 0, 4, 5, 4, "stone_bricks")
    b.fill(1, 3, 1, 3, 3, 3, "oak_planks")
    b.fill(0, 6, 0, 4, 6, 4, "stone_bricks")
    for x in range(5):
        for z in range(5):
            if (x in (0, 4) or z in (0, 4)) and (x + z) % 2 == 0:
                b.set(x, 7, z, "stone_bricks")
    # Ways onto the walls: left and right (behind the front row) and both ends of the back
    for y in (4, 5):
        for x, z in ((0, 3), (4, 3), (1, 0), (3, 0)):
            b.set(x, y, z, "air")
    b.door(2, 1, 0, "south", "spruce")
    b.ladder(2, 1, 6, 3, "north")
    b.torch(1, 2, 2, "east")
    b.torch(2, 5, 1, "south")
    b.save()


def double_doors(b, z):
    """A way through a wall, 2 wide."""
    b.door(3, 1, z, "north", "spruce", "left")
    b.door(4, 1, z, "north", "spruce", "right")


def stone_wall_gate():
    # The stone wall with doors, and two posts with torches next to them. The walkway goes on over the gate.
    b = Building("stone_wall_gate", 8, 8, 2)
    b.fill(0, 0, 0, 7, 1, 1, "cobblestone")
    b.fill(0, 2, 0, 7, 3, 1, "stone_bricks")
    b.fill(0, 4, 1, 7, 4, 1, "stone_bricks")
    for x in (0, 2, 3, 4, 5, 6):
        b.set(x, 5, 1, "stone_bricks")
    b.fill(3, 1, 0, 4, 2, 1, "air")
    double_doors(b, 1)
    for x in (2, 5):
        b.set(x, 6, 1, "stone_bricks")
        b.set(x, 7, 1, "torch")
    b.save()


def wooden_wall_gate():
    b = Building("wooden_wall_gate", 8, 7, 1)
    b.fill(0, 0, 0, 7, 0, 0, "cobblestone")
    b.fill(0, 1, 0, 7, 3, 0, "oak_planks")
    for x, top in ((0, 4), (2, 5), (5, 5), (6, 4)):
        b.fill(x, 1, 0, x, top, 0, "spruce_log", axis="y")
    b.fill(3, 4, 0, 4, 4, 0, "spruce_log", axis="x")
    double_doors(b, 0)
    for x in (2, 5):
        b.set(x, 6, 0, "torch")
    b.save()


def wooden_wall():
    b = Building("wooden_wall", 8, 5, 1)
    b.fill(0, 0, 0, 7, 0, 0, "cobblestone")
    for x in range(8):
        if x % 2 == 0:
            b.fill(x, 1, 0, x, 4, 0, "spruce_log", axis="y")
        else:
            b.fill(x, 1, 0, x, 3, 0, "oak_planks")
    b.save()


def wooden_wall_corner():
    b = Building("wooden_wall_corner", 3, 8, 3)
    b.fill(0, 0, 0, 2, 0, 2, "cobblestone")
    b.ring(0, 1, 0, 2, 3, 2, "oak_planks")
    b.fill(0, 4, 0, 2, 4, 2, "spruce_planks")
    b.ring(0, 5, 0, 2, 5, 2, "oak_fence")
    b.corners(0, 1, 0, 2, 6, 2, "spruce_log", axis="y")
    for x in range(3):
        for z in range(3):
            b.slab(x, 7, z, "spruce_slab")
    b.door(1, 1, 0, "south", "spruce")
    b.ladder(1, 1, 4, 1, "north")
    b.save()


for make in (starter_hut, big_house, farm_house, castle, restaurant, well, storage_room, stone_wall, stone_wall_corner,
             stone_wall_gate, wooden_wall, wooden_wall_corner, wooden_wall_gate):
    make()
