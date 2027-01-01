"""
Makes the building files (vanilla structure .nbt) and prints what each one is worth in materials, so the price in
Buildings.java can be at least that much (else players could build, break and sell for profit).
Run from the project folder:  python3 -I tools/make_buildings.py

Every building: x = width, y = up, z = depth. y 0 is the floor and sits in the ground. The door is in the middle of the
front, and the front is the highest z (south). Buildings with a floor above y 0 have a part underground (or under water).
"""
import gzip
import math
import struct
from collections import Counter
from fractions import Fraction
from pathlib import Path

OUT = Path("src/main/resources/data/construction_mod/structure")
DATA_VERSION = 4903  # Minecraft 26.2


# --- A tiny NBT writer: byte, int, str, list and dict are all a structure file needs ---
class Byte(int):
    pass


def tag_id(v):
    return {Byte: 1, int: 3, str: 8, list: 9, dict: 10}[type(v)]


def text(s):
    data = s.encode()
    return struct.pack(">H", len(data)) + data


def payload(v):
    if isinstance(v, Byte):
        return struct.pack(">b", v)
    if isinstance(v, int):
        return struct.pack(">i", v)
    if isinstance(v, str):
        return text(v)
    if isinstance(v, list):
        return struct.pack(">bi", tag_id(v[0]) if v else 0, len(v)) + b"".join(payload(x) for x in v)
    return b"".join(struct.pack(">b", tag_id(x)) + text(k) + payload(x) for k, x in v.items()) + b"\0"


class Building:
    def __init__(self, name, width, height, depth, floor=0, empty=False):
        """floor = the layer that is level with the ground. empty = leave the world as it is where nothing is set (else air)."""
        self.name = name
        self.size = (width, height, depth)
        # Air everywhere, so grass and flowers inside are cleared
        self.floor = floor
        # What is inside hoppers and dispensers, and what that is worth
        self.contents = {}
        self.extra = Counter()
        self.blocks = {} if empty else {(x, y, z): ("air", ()) for y in range(height) for z in range(depth) for x in range(width)}

    def set(self, x, y, z, block, **props):
        assert all(0 <= at < size for at, size in zip((x, y, z), self.size)), (x, y, z)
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

    # Redstone. Directions say where the signal goes; the game's own "facing" of repeaters and comparators is the other way.
    def dust(self, x, y, z, power=0):
        """Lies on the block below. How it is joined is worked out when saving."""
        self.set(x, y, z, "redstone_wire", power=str(power))

    def repeater(self, x, y, z, to, delay=1, powered=False):
        self.set(x, y, z, "repeater", facing=OPPOSITE[to], delay=str(delay), locked="false", powered=str(powered).lower())

    def comparator(self, x, y, z, to):
        self.set(x, y, z, "comparator", facing=OPPOSITE[to], mode="compare", powered="false")

    def red_torch(self, x, y, z, facing=None, lit=True):
        """facing = away from the block it hangs on; None = standing."""
        if facing:
            self.set(x, y, z, "redstone_wall_torch", facing=facing, lit=str(lit).lower())
        else:
            self.set(x, y, z, "redstone_torch", lit=str(lit).lower())

    def switch(self, x, y, z, block="lever", facing=None):
        """A lever or button. facing = away from the wall it hangs on; None = on the floor."""
        self.set(x, y, z, block, face="wall" if facing else "floor", facing=facing or "south", powered="false")

    def hopper(self, x, y, z, to, enabled=True):
        self.set(x, y, z, "hopper", facing=to, enabled=str(enabled).lower())

    def fill_slots(self, x, y, z, kind, *stacks):
        """Puts (item, count, name) in the slots of a hopper or dispenser. Count what it is worth in self.extra."""
        self.contents[x, y, z] = {"id": "minecraft:" + kind, "Items": [
            {"Slot": Byte(slot), "id": "minecraft:" + item, "count": count, **({"components": {"minecraft:custom_name": name}} if name else {})}
            for slot, (item, count, name) in enumerate(stacks)]}

    def join_dust(self):
        """Like the game does, so the preview and the first moment after building are right."""
        block = lambda x, y, z: self.blocks.get((x, y, z), ("air", ()))
        for (x, y, z), (name, props) in list(self.blocks.items()):
            if name != "redstone_wire":
                continue
            sides = {}
            for side, (dx, dz) in STEPS.items():
                beside, beside_props = block(x + dx, y, z + dz)
                facing = dict(beside_props).get("facing")
                joined = beside in SIGNALS or beside == "repeater" and facing in (side, OPPOSITE[side]) or beside == "observer" and facing == side
                up = (is_solid(beside) or beside == "glass") and not is_solid(block(x, y + 1, z)[0]) and block(x + dx, y + 1, z + dz)[0] == "redstone_wire"
                down = not is_solid(beside) and block(x + dx, y - 1, z + dz)[0] == "redstone_wire"
                sides[side] = "up" if up else "side" if joined or down else "none"
            on = {side for side in sides if sides[side] != "none"}
            # Joined on one side only: it goes straight on. On no side: a cross
            for side in STEPS:
                if not on or on == {OPPOSITE[side]}:
                    sides[side] = "side"
            self.set(x, y, z, name, power=dict(props)["power"], **sides)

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
        self.join_dust()
        palette = sorted(set(self.blocks.values()))
        states = [{"Name": "minecraft:" + b, **({"Properties": dict(p)} if p else {})} for b, p in palette]
        index = {b: i for i, b in enumerate(palette)}
        blocks = [{"pos": list(pos), "state": index[b], **({"nbt": self.contents[pos]} if pos in self.contents else {})}
                  for pos, b in self.blocks.items()]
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
        total.update(self.extra)
        total["logs"] += total.pop("planks", 0) / 4
        costs = {m: math.ceil(total[m]) for m in MATERIALS if total[m] > 0}
        width, height, depth = self.size
        floor = f", floor {self.floor}" if self.floor else ""
        print(f"{self.name}: {width}, {depth}, {height}{floor} |", ", ".join(f"{m} {n}" for m, n in costs.items()),
              f"| {sum(math.ceil(n / 64) for n in costs.values())} inventory slots")


OPPOSITE = {"north": "south", "south": "north", "east": "west", "west": "east"}
STEPS = {"north": (0, -1), "south": (0, 1), "east": (1, 0), "west": (-1, 0)}
# Redstone dust joins these on every side
SIGNALS = ("redstone_wire", "comparator", "redstone_torch", "redstone_wall_torch", "lever", "stone_button", "redstone_block", "target",
           "daylight_detector", "stone_pressure_plate")


def is_solid(block):
    """Full blocks that carry a signal (only the ones used next to redstone)."""
    return block.endswith(("bricks", "planks", "_log", "wool")) or block in (
        "cobblestone", "stone", "furnace", "dispenser", "redstone_lamp", "waxed_copper_bulb", "target", "sand", "dirt", "mud")


MATERIALS = ("logs", "cobblestone", "coal", "glass", "wool", "iron", "copper", "wheat", "seeds", "carrot", "potato", "beetroot_seeds",
             "books", "redstone", "quartz", "slime", "gold", "glowstone", "string", "blaze_rod", "honeycomb", "soul_sand", "melon_seeds",
             "sugar_cane", "obsidian", "sand", "gravel", "red_dye", "white_dye")
WOODS = ("dark_oak", "oak", "spruce", "birch", "mangrove")


def worth(block):
    """What it takes to craft one block. Stone bricks: a coal smelts 8 stone."""
    f = Fraction
    for wood in WOODS:
        for start in (wood, "stripped_" + wood):
            if block.startswith(start + "_"):
                return {
                    "log": {"logs": 1}, "planks": {"planks": 1}, "stairs": {"planks": f(3, 2)}, "slab": {"planks": f(1, 2)},
                    "fence": {"planks": f(5, 3)}, "fence_gate": {"planks": 4}, "door": {"planks": 2},
                    "pressure_plate": {"planks": 2}, "trapdoor": {"planks": 3}, "leaves": {},
                }[block[len(start) + 1:]]
    if block.startswith("stone_brick") or block == "chiseled_stone_bricks":
        n = f(1, 2) if block.endswith("slab") else 1
        return {"cobblestone": n, "coal": f(n) / 8}
    if block.endswith("_concrete"):
        return {"sand": f(1, 2), "gravel": f(1, 2), block.replace("concrete", "dye"): f(1, 8)}
    if block.endswith("_bed"):
        return {"wool": 3, "planks": 3}
    if block.endswith("_wool"):
        return {"wool": 1}
    if block.endswith("_carpet"):
        return {"wool": f(2, 3)}
    stick, stone, torch = f(1, 2), {"cobblestone": 1, "coal": f(1, 8)}, {"redstone": 1, "planks": f(1, 2)}
    redstone = {
        "redstone_wire": {"redstone": 1}, "redstone_torch": torch, "redstone_wall_torch": torch, "redstone_block": {"redstone": 9},
        "repeater": {"cobblestone": 3, "coal": f(3, 8), "redstone": 3, "planks": 2 * stick},
        "comparator": {"cobblestone": 3, "coal": f(3, 8), "redstone": 3, "planks": 3 * stick, "quartz": 1},
        "lever": {"cobblestone": 1, "planks": stick}, "stone_button": stone, "stone_pressure_plate": {"cobblestone": 2, "coal": f(1, 4)},
        "piston": {"planks": 3, "cobblestone": 4, "iron": 1, "redstone": 1}, "piston_head": {},
        "sticky_piston": {"planks": 3, "cobblestone": 4, "iron": 1, "redstone": 1, "slime": 1},
        "observer": {"cobblestone": 6, "redstone": 2, "quartz": 1}, "hopper": {"iron": 5, "planks": 8},
        "dispenser": {"cobblestone": 7, "redstone": 1, "string": 3, "planks": 3 * stick},
        "iron_door": {"iron": 2}, "iron_trapdoor": {"iron": 4}, "target": {"redstone": 4, "wheat": 9},
        "redstone_lamp": {"redstone": 4, "glowstone": 4}, "daylight_detector": {"glass": 3, "quartz": 3, "planks": f(3, 2)},
        "waxed_copper_bulb": {"copper": f(27, 4), "blaze_rod": f(1, 4), "redstone": f(1, 4), "honeycomb": 1},
        "rail": {"iron": f(6, 16), "planks": stick / 16}, "powered_rail": {"gold": 1, "redstone": f(1, 6), "planks": stick / 6},
        "soul_sand": {"soul_sand": 1}, "bubble_column": {}, "mud": {}, "sugar_cane": {"sugar_cane": 1}, "melon_stem": {"melon_seeds": 1},
    }
    if block in redstone:
        return redstone[block]
    return {
        "air": {}, "water": {}, "grass_block": {}, "dirt": {}, "dirt_path": {}, "farmland": {},
        "cobblestone": {"cobblestone": 1}, "cobblestone_stairs": {"cobblestone": 1}, "cobblestone_wall": {"cobblestone": 1}, "cobblestone_slab": {"cobblestone": f(1, 2)},
        "furnace": {"cobblestone": 8}, "smoker": {"cobblestone": 8, "logs": 4},
        "campfire": {"logs": 3, "coal": 2, "planks": f(3, 2)},
        "glass_pane": {"glass": f(6, 16)}, "iron_bars": {"iron": f(6, 16)}, "cauldron": {"iron": 7},
        "wall_torch": {"coal": f(1, 4), "planks": f(1, 8)}, "torch": {"coal": f(1, 4), "planks": f(1, 8)},
        "lantern": {"iron": f(8, 9), "coal": f(1, 4), "planks": f(1, 8)},
        "chest": {"planks": 8}, "copper_chest": {"copper": 8, "planks": 8}, "barrel": {"planks": 7}, "crafting_table": {"planks": 4}, "composter": {"planks": f(7, 2)},
        "ladder": {"planks": f(7, 6)}, "hay_block": {"wheat": 9}, "wheat": {"seeds": 1},
        "carrots": {"carrot": 1}, "potatoes": {"potato": 1}, "beetroots": {"beetroot_seeds": 1},
        "glass": {"glass": 1}, "bookshelf": {"books": 3, "planks": 6}, "lectern": {"books": 3, "planks": 8},
        "blast_furnace": {"iron": 5, "cobblestone": 11, "coal": f(3, 4)}, "smithing_table": {"iron": 2, "planks": 4},
        "grindstone": {"cobblestone": f(1, 2), "coal": f(1, 16), "planks": 3}, "obsidian": {"obsidian": 1}, "sand": {"sand": 1},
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


def mine_entrance():
    # A hut on top of a shaft with a ladder: floor (y 20) level with the ground
    b = Building("mine_entrance", 7, 28, 7, floor=20, empty=True)
    g = 20
    b.fill(0, g, 0, 6, 27, 6, "air")
    b.fill(0, g, 0, 6, g, 6, "spruce_planks")
    b.ring(0, g, 0, 6, g, 6, "cobblestone")
    b.ring(0, g + 1, 0, 6, g + 1, 6, "cobblestone")
    b.ring(0, g + 2, 0, 6, g + 3, 6, "spruce_planks")
    b.corners(0, g + 1, 0, 6, g + 3, 6, "oak_log", axis="y")
    b.roof_x(0, 6, g + 4, 0, 6, "cobblestone_stairs", "cobblestone", "cobblestone_slab", "spruce_planks")
    b.door(3, g + 1, 6, "north", "spruce")
    b.panes((1, g + 2, 6), (5, g + 2, 6), (0, g + 2, 3), (6, g + 2, 3))
    b.chest(5, g + 1, 2, "west")
    b.set(5, g + 1, 1, "crafting_table")
    b.set(1, g + 1, 1, "barrel", facing="up", open="false")
    b.torch(1, g + 3, 3, "east")
    b.torch(5, g + 3, 3, "west")
    # The shaft has stone all around, so no water, lava or gravel comes in. Every 5 blocks a floor, so you can't fall far.
    b.ring(1, 4, 0, 5, g - 1, 4, "cobblestone")
    b.fill(2, 4, 1, 4, g - 1, 3, "air")
    for y in (9, 14):
        b.fill(2, y, 1, 4, y, 3, "spruce_planks")
    for y in (7, 12, 17):
        b.torch(2, y, 2, "east")
    # The room at the bottom, with doors to three sides: dig on from there
    b.fill(0, 0, 0, 6, 0, 6, "cobblestone")
    b.fill(0, 4, 0, 6, 4, 6, "cobblestone")
    b.ring(0, 1, 0, 6, 3, 6, "cobblestone")
    b.fill(1, 1, 1, 5, 3, 5, "air")
    b.corners(1, 1, 1, 5, 3, 5, "oak_log", axis="y")
    b.door(0, 1, 3, "west", "spruce")
    b.door(6, 1, 3, "east", "spruce")
    b.door(3, 1, 6, "south", "spruce")
    b.chest(1, 1, 2, "east")
    b.set(5, 1, 2, "furnace", facing="west", lit="false")
    b.torch(2, 3, 5, "north")
    b.torch(4, 3, 5, "north")
    b.ladder(3, 1, g, 1, "south")
    b.save()


def animal_barn():
    b = Building("animal_barn", 15, 13, 13)
    b.fill(0, 0, 0, 14, 0, 12, "grass_block", snowy="false")
    b.ring(0, 0, 0, 14, 0, 12, "cobblestone")
    b.fill(6, 0, 1, 8, 0, 12, "cobblestone")
    b.ring(0, 1, 0, 14, 1, 12, "cobblestone")
    b.ring(0, 2, 0, 14, 4, 12, "mangrove_planks")
    b.corners(0, 1, 0, 14, 4, 12, "spruce_log", axis="y")
    b.roof_x(0, 14, 5, 0, 12, "spruce_stairs", "spruce_planks", "spruce_slab", "mangrove_planks")
    # Four pens with a gate and water, and a path in the middle
    for x in (5, 9):
        b.fill(x, 1, 1, x, 1, 11, "oak_fence")
        for z in (3, 9):
            b.set(x, 1, z, "oak_fence_gate", facing="west" if x == 5 else "east", in_wall="false", open="false", powered="false")
    b.fill(1, 1, 6, 4, 1, 6, "oak_fence")
    b.fill(10, 1, 6, 13, 1, 6, "oak_fence")
    for x in (1, 13):
        for z in (1, 11):
            b.set(x, 0, z, "water", level="0")
    # Wide gate in the front
    b.fill(6, 1, 12, 8, 3, 12, "air")
    for x in (5, 9):
        b.fill(x, 1, 12, x, 4, 12, "spruce_log", axis="y")
    for x in (6, 7, 8):
        b.set(x, 1, 12, "oak_fence_gate", facing="north", in_wall="false", open="false", powered="false")
    # Hay at the back
    b.set(6, 1, 1, "hay_block", axis="x")
    b.set(7, 1, 1, "hay_block", axis="y")
    b.set(8, 1, 1, "hay_block", axis="z")
    b.set(7, 2, 1, "hay_block", axis="x")
    b.chest(8, 1, 2, "west")
    for z in (3, 9):
        b.fill(1, 4, z, 13, 4, z, "spruce_log", axis="x")
        for x in (3, 7, 11):
            b.lantern(x, 3, z)
    b.panes(*[(x, 3, z) for x in (0, 14) for z in (2, 4, 8, 10)], (7, 7, 0), (7, 7, 12), (6, 7, 12), (8, 7, 12))
    b.save()


def greenhouse():
    b = Building("greenhouse", 11, 10, 9)
    b.fill(0, 0, 0, 10, 0, 8, "farmland", moisture="7")
    b.ring(0, 0, 0, 10, 0, 8, "stone_bricks")
    b.ring(0, 1, 0, 10, 1, 8, "stone_bricks")
    b.ring(0, 2, 0, 10, 3, 8, "glass")
    b.corners(0, 1, 0, 10, 3, 8, "spruce_log", axis="y")
    # A glass roof with wooden beams
    for i in range(5):
        for z in (i, 8 - i):
            b.fill(0, 4 + i, z, 10, 4 + i, z, "glass")
            for x in (0, 5, 10):
                b.set(x, 4 + i, z, "spruce_log", axis="z")
        for x in (0, 10):
            b.fill(x, 4 + i, i + 1, x, 4 + i, 7 - i, "glass") if i < 4 else None
    b.fill(0, 8, 4, 10, 8, 4, "spruce_log", axis="x")
    b.fill(5, 0, 1, 5, 0, 7, "dirt_path")
    b.fill(1, 0, 4, 9, 0, 4, "dirt_path")
    for x in (3, 7):
        b.set(x, 0, 4, "water", level="0")
    b.torch(1, 3, 4, "east")
    b.torch(9, 3, 4, "west")
    for xs, zs, crop in ((range(1, 5), range(5, 8), "wheat"), (range(1, 5), range(1, 4), "carrots"),
                         (range(6, 10), range(5, 8), "potatoes"), (range(6, 10), range(1, 4), "beetroots")):
        for x in xs:
            for z in zs:
                b.set(x, 1, z, crop, age="0")
    # Path under a full block turns into dirt
    for x, block, props in ((1, "composter", {"level": "0"}), (9, "barrel", {"facing": "up", "open": "false"})):
        b.set(x, 0, 4, "dirt")
        b.set(x, 1, 4, block, **props)
    b.door(5, 1, 8, "north", "spruce")
    b.save()


def library():
    b = Building("library", 11, 11, 12)
    b.fill(0, 0, 0, 10, 0, 11, "spruce_planks")
    b.ring(0, 0, 0, 10, 0, 10, "cobblestone")
    b.fill(0, 0, 11, 10, 0, 11, "stone_bricks")
    b.ring(0, 1, 0, 10, 4, 10, "stone_bricks")
    b.corners(0, 1, 0, 10, 4, 10, "dark_oak_log", axis="y")
    b.roof_x(0, 10, 5, 0, 10, "dark_oak_stairs", "dark_oak_planks", "dark_oak_slab", "dark_oak_planks")
    b.door(5, 1, 10, "north", "dark_oak")
    for y in (2, 3):
        b.panes(*[(x, y, 10) for x in (2, 3, 7, 8)], *[(x, y, z) for x in (0, 10) for z in (3, 8)])
    b.panes((5, 7, 10), (5, 7, 0), (4, 7, 10), (6, 7, 10))
    # 18 bookshelves, two blocks away from the marked place: an enchanting table there gets to level 30 (it needs 15).
    # The blocks in between must stay empty.
    b.fill(3, 1, 1, 7, 2, 1, "bookshelf")
    for x in (3, 7):
        b.fill(x, 1, 2, x, 1, 5, "bookshelf")
    b.fill(4, 0, 2, 6, 0, 5, "dark_oak_planks")
    b.set(5, 0, 3, "chiseled_stone_bricks")
    # Reading corners
    for x, side in ((2, "west"), (8, "east")):
        b.stairs(x, 1, 8, "dark_oak_stairs", side)
    b.table(3, 1, 8, "dark_oak")
    b.table(7, 1, 8, "dark_oak")
    b.set(1, 1, 1, "lectern", facing="south", has_book="false", powered="false")
    b.chest(9, 1, 1, "south")
    for z in (3, 7):
        b.fill(1, 5, z, 9, 5, z, "dark_oak_log", axis="x")
        for x in (2, 5, 8):
            b.lantern(x, 4, z)
    # Steps to walk to the door and lamps next to it
    for x in (3, 7):
        b.set(x, 1, 11, "dark_oak_fence")
        b.set(x, 2, 11, "lantern", hanging="false", waterlogged="false")
    b.save()


def smithy():
    b = Building("smithy", 11, 13, 9)
    b.fill(0, 0, 0, 10, 0, 8, "stone_bricks")
    b.ring(0, 0, 0, 10, 0, 8, "cobblestone")
    b.ring(0, 1, 0, 10, 1, 8, "cobblestone")
    b.ring(0, 2, 0, 10, 3, 8, "stone_bricks")
    b.corners(0, 1, 0, 10, 3, 8, "spruce_log", axis="y")
    b.roof_z(0, 10, 4, 0, 8, "cobblestone_stairs", "cobblestone", "cobblestone_slab", "spruce_planks")
    # The workshop is open in front
    b.fill(4, 1, 8, 9, 3, 8, "air")
    for x in (3, 6, 9):
        b.fill(x, 1, 8, x, 3, 8, "spruce_log", axis="y")
    # Furnaces with the chimney above. The smoke is a campfire on top, away from anything that burns.
    b.set(2, 1, 1, "furnace", facing="south", lit="false")
    b.set(3, 1, 1, "blast_furnace", facing="south", lit="false")
    b.set(4, 1, 1, "furnace", facing="south", lit="false")
    b.fill(2, 2, 1, 4, 3, 1, "cobblestone")
    b.fill(3, 4, 1, 3, 11, 1, "cobblestone")
    b.set(3, 12, 1, "campfire", facing="north", lit="true", signal_fire="false", waterlogged="false")
    b.set(6, 1, 1, "smithing_table")
    b.set(7, 1, 1, "crafting_table")
    b.set(8, 1, 1, "grindstone", face="floor", facing="south")
    b.set(9, 1, 1, "barrel", facing="up", open="false")
    b.set(9, 1, 3, "cauldron")
    # The place for the anvil
    b.set(6, 0, 4, "chiseled_stone_bricks")
    b.chest(1, 1, 4, "east")
    b.chest(1, 1, 6, "east")
    b.door(2, 1, 8, "north", "spruce")
    b.panes((0, 2, 3), (0, 2, 5), (10, 2, 3), (10, 2, 5), (0, 5, 4), (10, 5, 4))
    for x in (2, 8):
        b.fill(x, 4, 1, x, 4, 7, "spruce_log", axis="z")
        b.lantern(x, 3, 5)
    b.fill(3, 4, 1, 3, 4, 1, "cobblestone")
    b.save()


def nether_portal():
    # The frame is real; light it yourself with flint and steel
    b = Building("nether_portal", 10, 9, 7)
    b.fill(0, 0, 0, 9, 0, 6, "stone_bricks")
    b.ring(0, 0, 0, 9, 0, 6, "cobblestone")
    b.fill(3, 0, 3, 6, 4, 3, "obsidian")
    b.fill(4, 1, 3, 5, 3, 3, "air")
    # An arch of stone around it
    for x, side in ((2, "east"), (7, "west")):
        b.fill(x, 1, 3, x, 5, 3, "stone_bricks")
        out = 1 if x == 2 else 8
        b.fill(out, 1, 3, out, 3, 3, "stone_bricks")
        b.stairs(out, 4, 3, "stone_brick_stairs", side)
        b.stairs(x, 6, 3, "stone_brick_stairs", side)
    b.fill(3, 5, 3, 6, 6, 3, "stone_bricks")
    b.fill(4, 7, 3, 5, 7, 3, "chiseled_stone_bricks")
    # Four pillars with a fire on top
    for x in (0, 9):
        for z in (0, 6):
            b.fill(x, 1, z, x, 3, z, "stone_bricks")
            b.set(x, 4, z, "campfire", facing="north", lit="true", signal_fire="false", waterlogged="false")
    for z in (0, 6):
        for x in (1, 2, 7, 8):
            b.set(x, 1, z, "stone_brick_wall")
    for x in (0, 9):
        for z in (1, 2, 4, 5):
            b.set(x, 1, z, "stone_brick_wall")
    b.save()


# --- Roads and bridges. Every open side has the same row: stone bricks, 3 cobblestone, stone bricks. Pieces find each
# other by it (Placement.goesOn), so keep it the same everywhere.

def road_floor(b, x0, y, z0, x1, z1):
    b.fill(x0, y, z0, x1, y, z1, "cobblestone")


def lamppost(b, x, y, z):
    b.fill(x, y, z, x, y + 2, z, "spruce_fence")
    b.set(x, y + 3, z, "lantern", hanging="false", waterlogged="false")


def road():
    b = Building("road", 5, 5, 8)
    b.fill(0, 0, 0, 4, 0, 7, "stone_bricks")
    b.fill(1, 0, 0, 3, 0, 7, "cobblestone")
    lamppost(b, 0, 1, 2)
    lamppost(b, 4, 1, 6)
    b.save()


def road_corner(name, open_x):
    b = Building(name, 5, 5, 5)
    b.fill(0, 0, 0, 4, 0, 4, "stone_bricks")
    b.fill(1, 0, 1, 3, 0, 4, "cobblestone")
    b.fill(open_x, 0, 1, open_x, 0, 3, "cobblestone")
    lamppost(b, 4 - open_x, 1, 0)
    b.save()


def road_corner_right():
    road_corner("road_corner_right", 4)


def road_corner_left():
    road_corner("road_corner_left", 0)


def road_crossing():
    b = Building("road_crossing", 5, 5, 5)
    b.fill(0, 0, 0, 4, 0, 4, "cobblestone")
    b.corners(0, 0, 0, 4, 0, 4, "stone_bricks")
    b.set(2, 0, 2, "chiseled_stone_bricks")
    lamppost(b, 0, 1, 0)
    lamppost(b, 4, 1, 4)
    b.save()


def bridge():
    # The lowest layer only has the tops of the pillars; Placement makes them longer, down to the ground
    b = Building("bridge", 5, 5, 8, floor=1, empty=True)
    b.fill(0, 1, 0, 4, 4, 7, "air")
    b.fill(0, 1, 0, 4, 1, 7, "stone_bricks")
    b.fill(1, 1, 0, 3, 1, 7, "cobblestone")
    for x in (0, 4):
        b.set(x, 0, 3, "stone_bricks")
        b.fill(x, 2, 0, x, 2, 7, "stone_brick_wall")
        b.set(x, 3, 3, "lantern", hanging="false", waterlogged="false")
    b.save()


# --- Just for fun ---

def leaves(b, cx, cy, cz, radius):
    """A ball of leaves around what is already there."""
    for x in range(b.size[0]):
        for y in range(b.size[1]):
            for z in range(b.size[2]):
                if (x - cx) ** 2 + ((y - cy) * 1.3) ** 2 + (z - cz) ** 2 <= radius ** 2 + 0.5 and (x, y, z) not in b.blocks:
                    b.set(x, y, z, "oak_leaves", distance="7", persistent="true", waterlogged="false")


def treehouse():
    b = Building("treehouse", 11, 17, 11, empty=True)
    b.fill(4, 0, 3, 6, 6, 5, "oak_log", axis="y")
    # Platform around the trunk, with the house at the back and a balcony in front
    b.fill(1, 7, 1, 9, 7, 9, "spruce_planks")
    b.fill(1, 8, 1, 9, 10, 9, "air")
    b.ring(1, 8, 1, 9, 8, 9, "oak_fence")
    b.fill(2, 8, 1, 8, 10, 6, "air")
    b.ring(2, 8, 1, 8, 10, 6, "oak_planks")
    b.corners(2, 8, 1, 8, 10, 6, "oak_log", axis="y")
    b.fill(2, 11, 1, 8, 13, 6, "air")
    b.roof_x(2, 8, 11, 1, 6, "spruce_stairs", "spruce_planks", "spruce_slab", "oak_planks")
    b.door(5, 8, 6, "north")
    b.panes((3, 9, 6), (7, 9, 6), (2, 9, 3), (2, 9, 4), (8, 9, 3), (8, 9, 4), (5, 9, 1), (5, 12, 1), (5, 12, 6))
    b.bed(3, 8, 2, "green")
    b.chest(7, 8, 2, "west")
    b.set(7, 8, 3, "crafting_table")
    b.torch(4, 10, 2, "south")
    b.torch(6, 10, 2, "south")
    b.ladder(5, 1, 7, 6, "south")
    # The house wall stands above the ladder's hole: come up one step further, on the balcony
    for y in range(1, 8):
        b.set(5, y, 6, "oak_log", axis="y")
    b.ladder(5, 1, 7, 7, "south")
    for x in (1, 9):
        b.set(x, 9, 9, "lantern", hanging="false", waterlogged="false")
    # Beams under the platform
    b.fill(1, 6, 4, 3, 6, 4, "oak_log", axis="x")
    b.fill(7, 6, 4, 9, 6, 4, "oak_log", axis="x")
    for at in ((1, 11, 2, 2), (9, 11, 2, 2), (5, 14, 3, 3), (2, 13, 4, 2), (8, 13, 4, 2), (0, 7, 3, 2), (10, 7, 3, 2), (5, 7, 0, 2)):
        leaves(b, *at)
    b.save()


def pirate_ship():
    # The back (z 24) points to the player. Floor 2 = the water: the hull goes 3 blocks deep.
    b = Building("pirate_ship", 9, 21, 25, floor=2, empty=True)
    half = {3: 0, 4: 1, 5: 2, 6: 3, 23: 3, **{z: 4 for z in range(7, 23)}}
    inside = {y: {(4 + dx, z) for z, h in half.items() for dx in range(-4, 5) if abs(dx) <= h - max(0, 2 - y)} for y in range(0, 6)}
    for y, cells in inside.items():
        for x, z in cells:
            edge = any((x + dx, z + dz) not in cells for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1)))
            if edge or (x, z) not in inside.get(y - 1, ()):
                b.set(x, y, z, "dark_oak_planks" if y < 5 else "spruce_planks") if y < 5 else b.set(x, y, z, "spruce_fence")
            else:
                b.set(x, y, z, "spruce_planks" if y == 4 else "air")
    for x, z in inside[5]:
        for y in range(6, 9):
            b.set(x, y, z, "air")
    # Cabin at the back, with a deck on top
    for z in range(17, 24):
        w = half[z]
        for x in range(4 - w, 5 + w):
            b.fill(x, 5, z, x, 7, z, "air")
            if z in (17, 23) or abs(x - 4) == w or (z == 22 and abs(x - 4) == 4):
                b.fill(x, 5, z, x, 7, z, "dark_oak_planks")
            b.set(x, 8, z, "spruce_planks")
            if z == 23 or abs(x - 4) == w or (z == 17 and abs(x - 4) not in (1, 2)):
                b.set(x, 9, z, "spruce_fence")
    b.door(4, 5, 17, "south", "spruce")
    b.panes((2, 6, 23), (3, 6, 23), (5, 6, 23), (6, 6, 23), (0, 6, 20), (8, 6, 20))
    b.bed(1, 5, 20, "red")
    b.chest(7, 5, 21, "west")
    b.table(5, 5, 20, "spruce")
    b.stairs(6, 5, 20, "spruce_stairs", "east")
    b.lantern(4, 7, 20)
    b.ladder(6, 5, 8, 16, "north")
    b.set(6, 9, 17, "air")
    b.set(4, 9, 23, "air")
    # A ladder up from the water
    b.fill(4, 2, 23, 4, 7, 23, "dark_oak_planks")
    b.ladder(4, 2, 8, 24, "south")
    # Masts with sails, a flag and a bowsprit
    for z, top in ((8, 16), (14, 18)):
        b.fill(4, 1, z, 4, top, z, "spruce_log", axis="y")
        for y0, y1, w in ((8, 11, 3), (13, 15, 2)):
            b.fill(4 - w, y1 + 1, z - 1, 4 + w, y1 + 1, z - 1, "spruce_log", axis="x")
            b.fill(4 - w, y0, z - 1, 4 + w, y1, z - 1, "white_wool")
    b.fill(4, 19, 14, 4, 20, 14, "spruce_fence")
    b.fill(4, 19, 15, 4, 20, 17, "black_wool")
    b.fill(4, 5, 0, 4, 5, 4, "spruce_log", axis="z")
    b.set(4, 4, 2, "lantern", hanging="true", waterlogged="false")
    # The hold below the deck
    b.ladder(4, 1, 4, 15, "south")
    for z in (11, 12):
        b.set(2, 1, z, "barrel", facing="up", open="false")
    b.set(2, 2, 11, "barrel", facing="up", open="false")
    b.chest(6, 1, 11, "west")
    b.chest(6, 1, 18, "west")
    b.lantern(4, 3, 11)
    b.lantern(4, 3, 19)
    b.save()


def disk(radius):
    """Cells (x, z) around (4, 4)."""
    most = {1: 2, 3: 10, 4: 17}[radius]
    return {(4 + x, 4 + z) for x in range(-4, 5) for z in range(-4, 5) if x * x + z * z <= most}


def lighthouse():
    b = Building("lighthouse", 9, 26, 9, empty=True)

    def layer(y, radius, wall, middle="air"):
        cells = disk(radius)
        for x, z in cells:
            edge = any((x + dx, z + dz) not in cells for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1)))
            b.set(x, y, z, wall if edge else middle)

    layer(0, 4, "stone_bricks", "spruce_planks")
    for y in range(1, 5):
        layer(y, 4, "stone_bricks")
    layer(5, 4, "stone_bricks", "stone_bricks")
    for y in range(5, 18):
        layer(y, 3, "stone_bricks" if y == 5 else "red_concrete" if (y - 6) // 3 % 2 == 0 else "white_concrete",
              "spruce_planks" if y in (5, 11) else "air")
    b.fill(4, 1, 1, 4, 4, 1, "stone_bricks")
    layer(18, 4, "stone_bricks", "stone_bricks")
    for y in (19, 20, 21, 22):
        layer(y, 4, "spruce_fence" if y == 19 else "air")
    # The light: a fire behind glass
    b.ring(3, 19, 3, 5, 21, 5, "glass")
    b.set(4, 19, 4, "campfire", facing="north", lit="true", signal_fire="false", waterlogged="false")
    layer(22, 3, "spruce_planks", "spruce_planks")
    b.fill(3, 23, 3, 5, 23, 5, "spruce_planks")
    b.set(4, 24, 4, "spruce_planks")
    b.set(4, 25, 4, "spruce_fence")
    b.ladder(4, 1, 18, 2, "south")
    b.door(4, 1, 8, "north", "spruce")
    b.panes((1, 9, 4), (7, 9, 4), (1, 15, 4), (7, 15, 4), (0, 2, 4), (8, 2, 4), (4, 9, 7), (4, 15, 7))
    b.torch(4, 3, 7, "north")
    b.torch(4, 7, 6, "north")
    b.torch(4, 13, 6, "north")
    b.chest(2, 1, 5, "east")
    b.set(6, 1, 5, "barrel", facing="up", open="false")
    b.save()


def windmill():
    b = Building("windmill", 13, 16, 8, empty=True)
    b.fill(3, 0, 0, 9, 14, 6, "air")
    b.fill(3, 0, 0, 9, 0, 6, "spruce_planks")
    b.ring(3, 0, 0, 9, 0, 6, "cobblestone")
    b.ring(3, 1, 0, 9, 3, 6, "stone_bricks")
    b.ring(3, 4, 0, 9, 10, 6, "birch_planks")
    b.corners(3, 1, 0, 9, 10, 6, "spruce_log", axis="y")
    b.fill(4, 5, 1, 8, 5, 5, "spruce_planks")
    b.roof_x(3, 9, 11, 0, 6, "spruce_stairs", "spruce_planks", "spruce_slab", "birch_planks")
    # The sails: 5 long, wool on one side
    b.fill(1, 4, 7, 11, 14, 7, "air")
    b.set(6, 9, 7, "spruce_log", axis="z")
    b.set(6, 9, 6, "spruce_log", axis="z")
    for i in range(1, 6):
        for x, y, wx, wy in ((6, 9 + i, 7, 9 + i), (6 + i, 9, 6 + i, 8), (6, 9 - i, 5, 9 - i), (6 - i, 9, 6 - i, 10)):
            b.set(x, y, 7, "spruce_fence")
            if i > 1:
                b.set(wx, wy, 7, "white_wool")
    b.fill(3, 1, 7, 9, 3, 7, "air")
    b.door(6, 1, 6, "north", "spruce")
    b.panes((4, 2, 6), (8, 2, 6), *[(x, y, 3) for x in (3, 9) for y in (2, 7)], (6, 7, 0), (6, 2, 0))
    # The mill stone, sacks of grain and a loft
    b.set(6, 1, 2, "grindstone", face="floor", facing="south")
    b.set(4, 1, 1, "hay_block", axis="y")
    b.set(4, 1, 2, "hay_block", axis="x")
    b.set(4, 2, 1, "hay_block", axis="z")
    b.set(8, 1, 4, "barrel", facing="up", open="false")
    b.set(8, 1, 5, "crafting_table")
    b.ladder(8, 1, 5, 1, "south")
    b.chest(4, 6, 1, "south")
    b.bed(5, 6, 1, "white")
    b.lantern(6, 4, 4)
    b.torch(6, 8, 1, "south")
    b.save()


def watchtower():
    b = Building("watchtower", 5, 14, 5)
    b.fill(0, 0, 0, 4, 0, 4, "cobblestone")
    b.corners(0, 1, 0, 4, 11, 4, "spruce_log", axis="y")
    for y in (3, 6):
        for i in (1, 2, 3):
            for x, z in ((i, 0), (0, i), (4, i)) + (((i, 4),) if y == 6 else ()):
                b.set(x, y, z, "oak_fence")
    b.fill(0, 8, 0, 4, 8, 4, "oak_planks")
    b.corners(0, 8, 0, 4, 8, 4, "spruce_log", axis="y")
    for i in (1, 2, 3):
        for x, z in ((i, 0), (i, 4), (0, i), (4, i)):
            b.set(x, 9, z, "oak_fence")
    # The ladder hangs on a post in the middle
    b.fill(2, 1, 1, 2, 7, 1, "spruce_log", axis="y")
    b.ladder(2, 1, 8, 2, "south")
    b.fill(0, 12, 0, 4, 12, 4, "spruce_slab", type="bottom", waterlogged="false")
    b.fill(1, 12, 1, 3, 12, 3, "spruce_planks")
    b.fill(1, 13, 1, 3, 13, 3, "spruce_slab", type="bottom", waterlogged="false")
    b.lantern(2, 11, 2)
    b.chest(1, 9, 1, "south")
    b.set(1, 1, 3, "torch")
    b.set(3, 1, 3, "torch")
    b.save()


def arena():
    s = 17
    b = Building("arena", s, 7, s)
    sides = ("west", "east", "north", "south")
    for x in range(s):
        for z in range(s):
            to_edge = (x, s - 1 - x, z, s - 1 - z)
            r = min(to_edge)
            side = sides[to_edge.index(r)]
            corner = to_edge.count(r) > 1
            b.set(x, 0, z, "sand" if r >= 4 else "cobblestone")
            if r == 0:
                b.fill(x, 1, z, x, 3, z, "stone_bricks")
                if (x + z) % 2 == 0:
                    b.set(x, 4, z, "stone_brick_wall")
            elif r in (1, 2):
                # Two rows of seats
                y = 3 - r
                b.fill(x, 1, z, x, y, z, "cobblestone")
                b.set(x, y, z, "stone_bricks") if corner else b.stairs(x, y, z, "stone_brick_stairs", side)
            elif r == 3:
                b.fill(x, 1, z, x, 2, z, "spruce_fence")
    # Ways in at the front and the back, with gates to close the ring
    for z0, z1, gate in ((13, 16, 13), (0, 3, 3)):
        b.fill(7, 1, z0, 9, 4, z1, "air")
        for x in (6, 10):
            b.fill(x, 1, z0, x, 3, z1, "stone_bricks")
        for x in (7, 8, 9):
            for y in (1, 2):
                b.set(x, y, gate, "spruce_fence_gate", facing="north", in_wall="false", open="false", powered="false")
    for x in (0, 16):
        for z in (0, 16):
            b.fill(x, 4, z, x, 5, z, "stone_bricks")
            b.set(x, 6, z, "torch")
    for x in (6, 10):
        for z in (3, 13):
            b.set(x, 4, z, "torch")
    for x, z in ((3, 3), (13, 3), (3, 13), (13, 13)):
        b.fill(x, 1, z, x, 3, z, "spruce_log", axis="y")
        b.set(x, 4, z, "torch")
    b.save()


# --- Small redstone parts, to build your own machines with ---
# The signal goes in at the front (green wool) and comes out at the back (red wool), so parts can follow each other.
def part(name, width, height, depth, ins, outs):
    b = Building(name, width, height, depth)
    b.fill(0, 0, 0, width - 1, 0, depth - 1, "stone_bricks")
    for x in ins:
        b.set(x, 0, depth - 1, "lime_wool")
    for x in outs:
        b.set(x, 0, 0, "red_wool")
    return b


def not_gate():
    """On when the lever is off."""
    b = part("not_gate", 1, 2, 5, [0], [0])
    b.switch(0, 1, 4)
    b.dust(0, 1, 3)
    b.set(0, 1, 2, "stone_bricks")
    b.red_torch(0, 1, 1, "north")
    b.dust(0, 1, 0, 15)
    b.save()


def and_gate():
    """On when both levers are on: the dust on top goes off only when both torches beside it are off."""
    b = part("and_gate", 3, 3, 5, [0, 2], [1])
    for x in (0, 2):
        b.switch(x, 1, 4)
        b.repeater(x, 1, 3, "north")
        b.red_torch(x, 2, 2)
    b.fill(0, 1, 2, 2, 1, 2, "stone_bricks")
    b.dust(1, 2, 2, 15)
    b.red_torch(1, 1, 1, "north", lit=False)
    b.dust(1, 1, 0)
    b.save()


def or_gate():
    """On when one of the levers is on. The repeaters stop the signal from going back into the other side."""
    b = part("or_gate", 3, 2, 4, [0, 2], [1])
    for x in (0, 2):
        b.switch(x, 1, 3)
        b.repeater(x, 1, 2, "north")
    for x in range(3):
        b.dust(x, 1, 1)
    b.dust(1, 1, 0)
    b.save()


def timer():
    """12 repeaters of 0.4 seconds: the signal of the button comes out about 5 seconds later."""
    b = part("timer", 5, 2, 6, [0], [4])
    b.switch(0, 1, 5, "stone_button")
    for z in range(1, 5):
        b.repeater(0, 1, z, "north", 4)
        b.repeater(2, 1, z, "south", 4)
        b.repeater(4, 1, z, "north", 4)
    for x, z in ((0, 0), (1, 0), (2, 0), (2, 5), (3, 5), (4, 5), (4, 0)):
        b.dust(x, 1, z)
    b.save()


def blinker():
    """A torch that switches itself off and on, over and over. The lever stops it."""
    b = part("blinker", 3, 2, 5, [0], [1])
    b.set(0, 1, 3, "stone_bricks")
    b.switch(0, 1, 4, facing="south")
    b.red_torch(0, 1, 2, "north")
    for x, z, power in ((0, 1, 15), (0, 0, 14), (1, 0, 13), (2, 0, 12), (2, 3, 0), (1, 3, 0)):
        b.dust(x, 1, z, power)
    for z in (1, 2):
        b.repeater(2, 1, z, "south", 4)
    b.save()


def memory():
    """Left button: on, right button: off. Two torches that keep each other off."""
    b = part("memory", 4, 2, 4, [0, 3], [1])
    for x in (0, 3):
        b.set(x, 1, 2, "stone_bricks")
        b.switch(x, 1, 3, "stone_button", "south")
    b.red_torch(1, 1, 2, "east")
    b.dust(2, 1, 2, 15)
    b.red_torch(3, 1, 1, "north", lit=False)
    for x in range(4):
        b.dust(x, 1, 0)
    b.dust(0, 1, 1)
    b.save()


def on_off_button():
    """Press for on, press again for off: a copper bulb remembers it, the comparator looks at the bulb."""
    b = part("on_off_button", 1, 2, 4, [0], [0])
    b.switch(0, 1, 3, "stone_button", "south")
    b.set(0, 1, 2, "waxed_copper_bulb", lit="false", powered="false")
    b.comparator(0, 1, 1, "north")
    b.dust(0, 1, 0)
    b.save()


def signal_lift():
    """Takes a signal 4 blocks up."""
    b = part("signal_lift", 1, 6, 4, [0], [0])
    b.switch(0, 1, 3)
    b.repeater(0, 1, 2, "north")
    for y in (1, 3, 5):
        b.set(0, y, 1, "stone_bricks")
    b.red_torch(0, 2, 1)
    b.red_torch(0, 4, 1, lit=False)
    b.fill(0, 1, 0, 0, 3, 0, "stone_bricks")
    b.set(0, 4, 0, "red_wool")
    b.dust(0, 5, 0)
    b.save()


# --- Machines: tidy at the front, open at the back so you can see how they work ---
def automatic_door():
    b = Building("automatic_door", 8, 6, 5)
    b.fill(0, 0, 0, 7, 0, 4, "stone_bricks")
    b.fill(0, 1, 2, 7, 4, 2, "stone_bricks")
    for x in (0, 7):
        b.fill(x, 1, 2, x, 4, 2, "spruce_log", axis="y")
        b.set(x, 5, 2, "stone_brick_wall")
    for x in range(1, 7):
        b.slab(x, 5, 2, "stone_brick_slab")
    for x, hinge in ((3, "left"), (4, "right")):
        for dy, half in ((1, "lower"), (2, "upper")):
            b.set(x, dy, 2, "iron_door", facing="north", half=half, hinge=hinge, open="false", powered="false")
        for z in (1, 3):
            b.set(x, 1, z, "stone_pressure_plate", powered="false")
    for x in (2, 5):
        b.torch(x, 3, 3, "south")
        b.torch(x, 3, 1, "north")
    b.save()


def piston_door():
    """Two torches keep the pistons pushed out (shut): each powers the piston beside it and the block above itself, which powers
    the upper piston. A lever puts both torches out, and the wall opens."""
    b = Building("piston_door", 10, 6, 6)
    b.fill(0, 0, 0, 9, 0, 5, "stone_bricks")
    b.fill(0, 1, 4, 9, 4, 4, "stone_bricks")
    for x in range(0, 10, 2):
        b.set(x, 5, 4, "stone_bricks")
        b.slab(x + 1, 5, 4, "stone_brick_slab")
    b.fill(4, 1, 4, 5, 2, 4, "air")
    b.fill(1, 3, 3, 8, 3, 3, "stone_bricks")
    b.fill(4, 1, 3, 5, 2, 3, "stone_bricks")
    for side, x, head, facing in ((1, 2, 3, "east"), (8, 7, 6, "west")):
        for y in (1, 2):
            b.set(x, y, 3, "sticky_piston", facing=facing, extended="true")
            b.set(head, y, 3, "piston_head", facing=facing, type="sticky", short="false")
        b.red_torch(side, 1, 3, "south")
        b.set(side, 2, 3, "stone_bricks")
        b.set(side, 1, 2, "stone_bricks")
        b.repeater(side, 1, 1, "south")
    for x in range(9):
        b.dust(x, 1, 0)
    b.dust(0, 1, 1)
    # One lever outside, its signal goes through the wall; one inside. Repeaters, so the torch beside them can't get in
    b.switch(0, 1, 5, facing="south")
    b.repeater(0, 1, 3, "north")
    b.repeater(0, 1, 2, "north")
    b.switch(9, 1, 0)
    for x in (3, 6):
        b.torch(x, 3, 5, "south")
    b.save()


def drawbridge():
    """A bridge of iron trapdoors over a moat. They hang on the beams beside them, which have redstone on top."""
    b = Building("drawbridge", 8, 6, 8, floor=3, empty=True)
    b.fill(0, 4, 0, 7, 5, 7, "air")
    b.fill(0, 3, 0, 7, 3, 7, "stone_bricks")
    b.fill(0, 0, 1, 7, 2, 6, "stone_bricks")
    b.fill(1, 1, 2, 6, 2, 5, "water", level="0")
    b.fill(1, 3, 2, 6, 3, 5, "air")
    for x in (2, 5):
        b.fill(x, 3, 2, x, 3, 5, "stone_bricks")
        b.fill(x, 4, 6, x, 5, 6, "stone_brick_wall")
    for z in range(2, 6):
        for x, facing in ((3, "east"), (4, "west")):
            b.set(x, 3, z, "iron_trapdoor", facing=facing, half="top", open="false", powered="false", waterlogged="false")
        b.dust(2, 4, z)
        b.dust(5, 4, z)
    for x in range(2, 6):
        b.dust(x, 4, 1)
    b.switch(1, 4, 1)
    # To climb out of the moat
    for y in (1, 2, 3):
        b.set(1, y, 5, "ladder", facing="east", waterlogged=str(y < 3).lower())
    b.save()


def code_door():
    """4 levers: 1 and 3 must be up, 2 and 4 down. Behind each lever that must be up is a torch, behind the others a repeater:
    whatever is wrong puts power on the dust, and that keeps the door shut."""
    b = Building("code_door", 10, 5, 5)
    b.fill(0, 0, 0, 9, 0, 4, "stone_bricks")
    b.fill(0, 1, 3, 9, 3, 3, "stone_bricks")
    for x in range(10):
        b.slab(x, 4, 3, "stone_brick_slab")
    for x in (0, 9):
        b.set(x, 4, 3, "stone_bricks")
    for dy, half in ((1, "lower"), (2, "upper")):
        b.set(8, dy, 3, "iron_door", facing="north", half=half, hinge="right", open="false", powered="false")
    b.fill(1, 1, 1, 7, 1, 2, "stone_bricks")
    for x in range(1, 5):
        b.switch(x, 2, 4, facing="south")
        if x % 2:
            b.red_torch(x, 2, 2, "north")
        else:
            b.repeater(x, 2, 2, "north")
        b.dust(x, 2, 1, 15 if x % 2 else 14)
    b.dust(5, 2, 1, 13)
    b.set(6, 2, 1, "stone_bricks")
    b.red_torch(7, 2, 1, "east", lit=False)
    b.dust(7, 2, 2)
    # To get out again
    b.switch(9, 2, 2, "stone_button", "north")
    b.torch(6, 3, 4, "south")
    b.save()


def cane_farm():
    """An observer sees the sugar cane grow 3 high, and then all pistons push it into the water."""
    b = Building("cane_farm", 10, 7, 5)
    b.fill(0, 0, 0, 9, 1, 4, "stone_bricks")
    b.fill(0, 2, 0, 9, 3, 1, "stone_bricks")
    b.fill(1, 2, 4, 8, 2, 4, "stone_bricks")
    b.fill(8, 2, 2, 8, 2, 2, "stone_bricks")
    b.fill(1, 4, 0, 8, 4, 0, "stone_bricks")
    b.fill(8, 4, 1, 8, 5, 1, "stone_bricks")
    b.fill(1, 3, 4, 8, 5, 4, "glass")
    b.fill(8, 3, 2, 8, 5, 2, "glass")
    for x in range(1, 8):
        b.set(x, 2, 2, "sand")
        b.set(x, 3, 2, "sugar_cane", age="0")
        b.set(x, 4, 1, "piston", facing="south", extended="false")
        b.set(x, 5, 1, "observer", facing="south", powered="false")
        b.dust(x, 5, 0)
    for x in range(1, 9):
        b.set(x, 2, 3, "water", level=str(x - 1))
    b.hopper(8, 1, 3, "south")
    b.chest(8, 1, 4, "south")
    b.set(8, 2, 4, "glass")
    for x in (0, 9):
        b.fill(x, 2, 0, x, 5, 4, "stone_bricks")
        b.fill(x, 1, 4, x, 5, 4, "spruce_log", axis="y")
        b.fill(x, 1, 0, x, 5, 0, "spruce_log", axis="y")
        b.set(x, 6, 4, "torch")
    for x in range(1, 9):
        b.slab(x, 6, 4, "stone_brick_slab")
    b.save()


def melon_farm():
    """A melon grows behind each stem. The observer above the stem sees the stem turn to it, and the pistons break the melon.
    (An observer that looks at the melon's place sees the piston too, and never stops.) Hoppers can take things through mud
    and farmland, because those are not quite a full block high."""
    b = Building("melon_farm", 7, 7, 4)
    b.fill(0, 0, 0, 6, 2, 3, "stone_bricks")
    b.fill(0, 3, 0, 6, 4, 0, "stone_bricks")
    b.set(3, 3, 1, "stone_bricks")
    b.set(3, 4, 2, "stone_bricks")
    b.fill(1, 3, 3, 5, 4, 3, "glass")
    b.fill(1, 4, 1, 5, 4, 1, "glass")
    for x, to in ((1, "east"), (2, "east"), (3, "south"), (4, "west"), (5, "west")):
        b.hopper(x, 1, 2, to)
    b.chest(3, 1, 3, "south")
    b.set(3, 2, 3, "glass")
    b.set(3, 2, 2, "water", level="0")
    for x in (1, 2, 4, 5):
        b.hopper(x, 1, 1, "south")
        b.set(x, 2, 1, "mud")
        b.set(x, 2, 2, "farmland", moisture="7")
        b.set(x, 3, 2, "melon_stem", age="0")
        b.set(x, 3, 0, "piston", facing="south", extended="false")
        b.set(x, 4, 2, "observer", facing="down", powered="false")
    for x in range(1, 6):
        b.dust(x, 5, 0)
        b.dust(x, 5, 1)
        b.dust(x, 5, 2)
        b.slab(x, 5, 3, "stone_brick_slab")
    for x in (0, 6):
        b.fill(x, 3, 0, x, 4, 3, "stone_bricks")
        for z in (0, 3):
            b.fill(x, 1, z, x, 5, z, "spruce_log", axis="y")
        b.set(x, 6, 3, "torch")
    b.save()


def egg_farm():
    """Chickens walk on hoppers. Bring them yourself, with seeds."""
    b = Building("egg_farm", 4, 5, 4)
    b.fill(0, 0, 0, 3, 1, 3, "stone_bricks")
    b.ring(0, 2, 0, 3, 3, 3, "glass")
    b.corners(0, 1, 0, 3, 3, 3, "oak_log", axis="y")
    b.hopper(1, 1, 1, "south")
    b.hopper(2, 1, 1, "west")
    b.hopper(1, 1, 2, "south")
    b.hopper(2, 1, 2, "west")
    b.chest(1, 1, 3, "south")
    b.set(2, 2, 3, "oak_fence_gate", facing="south", in_wall="false", open="false", powered="false")
    for x in range(4):
        for z in range(4):
            b.slab(x, 4, z, "oak_slab")
    b.save()


def wheat_farm():
    """The button makes the dispensers pour out water, which takes the wheat to the chest. Press again to stop the water."""
    b = Building("wheat_farm", 7, 6, 10)
    b.fill(0, 0, 0, 6, 0, 9, "stone_bricks")
    b.fill(0, 1, 0, 6, 1, 8, "stone_bricks")
    b.ring(0, 2, 0, 6, 3, 8, "stone_bricks")
    b.fill(1, 3, 8, 5, 3, 8, "glass")
    for x, to in ((1, "east"), (2, "east"), (3, "south"), (4, "west"), (5, "west")):
        b.hopper(x, 1, 7, to)
    b.chest(3, 1, 8, "south")
    b.set(3, 2, 8, "glass")
    for x in range(1, 6):
        for z in range(1, 7):
            if (x, z) == (3, 4):
                # Keeps the ground wet. A slab on top, or the water that washes the wheat away would only run to this hole
                b.set(x, 2, z, "stone_brick_slab", type="top", waterlogged="true")
            else:
                b.set(x, 2, z, "farmland", moisture="7")
                b.set(x, 3, z, "wheat", age="0")
    # Not closer together: water between two sources becomes a source itself, and never stops
    for x in (2, 5):
        b.set(x, 3, 0, "dispenser", facing="south", triggered="false")
        b.fill_slots(x, 3, 0, "dispenser", ("water_bucket", 1, None))
        b.extra["iron"] += 3
    b.switch(6, 3, 9, "stone_button", "south")
    for z in range(1, 9):
        b.dust(6, 4, z)
    # Not right on the dispensers: blocks with something in them are placed last, and dust without a block below pops off
    # Glass between them: a powered block diagonally above a dispenser also counts, and then it can miss that the button is off
    for x in range(1, 7):
        b.set(x, 4, 0, "stone_bricks" if x in (2, 5) else "glass")
        if x > 1:
            b.dust(x, 5, 0)
    for z in (0, 8):
        b.set(0, 4, z, "stone_brick_wall")
        b.set(0, 5, z, "torch")
    b.save()


def super_smelter():
    """Chests on top for what you want to smelt, chests at the back for coal. Everything comes out in the chest at the front."""
    b = Building("super_smelter", 7, 6, 3)
    b.fill(0, 0, 0, 6, 0, 2, "stone_bricks")
    b.fill(0, 1, 0, 6, 1, 0, "stone_bricks")
    for x in range(1, 5):
        b.hopper(x, 1, 1, "east")
        b.set(x, 2, 1, "furnace", facing="south", lit="false")
        b.hopper(x, 3, 1, "down")
        b.hopper(x, 2, 0, "south")
    b.chest(5, 1, 1, "south")
    b.set(5, 2, 1, "glass")
    b.fill(5, 3, 1, 5, 4, 1, "stone_bricks")
    b.fill(5, 2, 0, 5, 3, 0, "stone_bricks")
    for x in (1, 3):
        b.double_chest(x, 4, 1, "south")
        b.double_chest(x + 1, 3, 0, "north")
    for x in (0, 6):
        b.fill(x, 1, 0, x, 4, 1, "stone_bricks")
        b.fill(x, 1, 1, x, 4, 1, "spruce_log", axis="y")
        b.set(x, 5, 1, "torch")
    b.save()


def item_sorter():
    """Items go along the top hoppers. A hopper below only takes what it already has in it. One too many and the comparator's
    signal gets long enough to open the hopper under it, which puts that one in the chest."""
    b = Building("item_sorter", 9, 6, 5)
    b.fill(0, 0, 0, 8, 0, 4, "stone_bricks")
    b.fill(0, 1, 3, 8, 4, 4, "stone_bricks")
    junk = ("stick", 1, "Keep me here")
    for x, item, material in ((1, "cobblestone", "cobblestone"), (3, "coal", "coal"), (5, "iron_ingot", "iron")):
        b.chest(x, 2, 4, "south")
        b.set(x, 3, 4, "glass")
        b.red_torch(x, 1, 3, "south")
        b.hopper(x, 2, 3, "south", enabled=False)
        b.hopper(x, 3, 3, "north")
        b.fill_slots(x, 3, 3, "hopper", (item, 18, None), junk, junk, junk, junk)
        b.extra[material] += 18
        b.extra["planks"] += 2
        b.set(x, 1, 2, "stone_bricks")
        b.set(x, 2, 2, "stone_bricks")
        b.comparator(x, 3, 2, "north")
        b.repeater(x, 1, 1, "south")
        b.set(x, 2, 1, "stone_bricks")
        b.dust(x, 3, 1)
        b.set(x, 1, 0, "stone_bricks")
        b.dust(x, 2, 0)
    for x in range(1, 7):
        b.hopper(x, 4, 3, "east")
    b.chest(1, 5, 3, "south")
    b.chest(7, 4, 3, "south")
    b.set(7, 4, 4, "air")
    for x in (0, 8):
        b.fill(x, 1, 4, x, 4, 4, "spruce_log", axis="y")
        b.set(x, 5, 4, "torch")
    b.save()


def water_elevator():
    """Soul sand makes bubbles that lift you. The other shaft is for going down: jump into the water. Open gates hold water back."""
    b = Building("water_elevator", 5, 16, 4)
    b.fill(0, 0, 0, 4, 0, 3, "stone_bricks")
    b.fill(0, 1, 0, 4, 13, 2, "stone_bricks")
    b.corners(0, 1, 0, 4, 13, 2, "spruce_log", axis="y")
    b.set(1, 0, 1, "soul_sand")
    b.fill(1, 1, 1, 1, 13, 1, "bubble_column", drag="false")
    b.fill(3, 1, 1, 3, 13, 1, "air")
    b.set(3, 1, 1, "water", level="0")
    for x in (1, 3):
        b.fill(x, 3, 2, x, 12, 2, "glass")
        b.fill(x, 1, 2, x, 2, 2, "spruce_fence_gate", facing="south", in_wall="false", open="true", powered="false")
    b.ring(0, 14, 0, 4, 14, 2, "spruce_fence")
    b.set(2, 14, 2, "spruce_fence_gate", facing="south", in_wall="false", open="false", powered="false")
    for x in (0, 4):
        for z in (0, 2):
            b.set(x, 15, z, "torch")
    b.torch(2, 3, 3, "south")
    b.save()


def night_light():
    b = Building("night_light", 3, 5, 3)
    b.fill(0, 0, 0, 2, 0, 2, "stone_bricks")
    b.fill(1, 1, 1, 1, 3, 1, "spruce_log", axis="y")
    b.set(1, 4, 1, "daylight_detector", inverted="true", power="0")
    for x, z in ((0, 1), (2, 1), (1, 0), (1, 2)):
        b.set(x, 4, z, "redstone_lamp", lit="false")
    b.save()


def target_range():
    """The lamp above a target lights up when you hit it."""
    b = Building("target_range", 7, 6, 11)
    b.fill(0, 0, 0, 6, 0, 10, "stone_bricks")
    b.fill(1, 0, 1, 5, 0, 7, "sand")
    b.fill(0, 1, 0, 6, 4, 0, "spruce_planks")
    for x, y in ((1, 2), (3, 3), (5, 1)):
        b.set(x, y, 0, "target", power="0")
        b.set(x, y + 1, 0, "redstone_lamp", lit="false")
    for x in (0, 6):
        b.fill(x, 1, 0, x, 4, 0, "spruce_log", axis="y")
        b.set(x, 5, 0, "torch")
        b.fill(x, 1, 1, x, 1, 8, "spruce_fence")
        b.set(x, 2, 8, "torch")
    for x in range(1, 6):
        b.slab(x, 5, 0, "spruce_slab")
        b.set(x, 1, 8, "spruce_fence")
    b.save()


def minecart_station():
    """Bring your own minecart. It stops at the end; the button sends it off again."""
    b = Building("minecart_station", 5, 6, 9)
    b.fill(0, 0, 0, 4, 0, 8, "stone_bricks")
    b.set(2, 1, 0, "stone_bricks")
    for z in range(1, 9):
        fast = z in (1, 4, 7)
        b.set(2, 1, z, "powered_rail" if fast else "rail", shape="north_south", waterlogged="false",
              **({"powered": str(z > 1).lower()} if fast else {}))
        if fast and z > 1:
            b.set(2, 0, z, "redstone_block")
    b.fill(3, 1, 0, 4, 1, 5, "stone_bricks")
    for x in (3, 4):
        b.stairs(x, 1, 6, "stone_brick_stairs", "north")
    b.switch(3, 2, 1, "stone_button")
    for z in (0, 5):
        b.fill(4, 2, z, 4, 4, z, "spruce_log", axis="y")
        b.fill(0, 1, z, 0, 4, z, "spruce_log", axis="y")
    for x in range(5):
        for z in range(6):
            b.slab(x, 5, z, "spruce_slab")
    b.torch(4, 3, 1, "south")
    b.torch(4, 3, 4, "north")
    b.save()



for make in (starter_hut, big_house, farm_house, castle, restaurant, well, storage_room, mine_entrance, animal_barn, greenhouse,
             library, smithy, nether_portal, stone_wall, stone_wall_corner, stone_wall_gate, wooden_wall, wooden_wall_corner,
             wooden_wall_gate, road, road_corner_right, road_corner_left, road_crossing, bridge, treehouse, pirate_ship,
             lighthouse, windmill, watchtower, arena,
             not_gate, and_gate, or_gate, timer, blinker, memory, on_off_button, signal_lift,
             automatic_door, piston_door, drawbridge, code_door, cane_farm, melon_farm, egg_farm, wheat_farm, super_smelter, item_sorter,
             water_elevator, night_light, target_range, minecart_station):
    make()
