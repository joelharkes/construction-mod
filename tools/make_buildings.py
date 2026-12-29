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

    def save(self):
        palette = sorted(set(self.blocks.values()))
        states = [{"Name": "minecraft:" + b, **({"Properties": dict(p)} if p else {})} for b, p in palette]
        blocks = [{"pos": list(pos), "state": palette.index(b)} for pos, b in self.blocks.items()]
        root = {"DataVersion": DATA_VERSION, "size": list(self.size), "palette": states, "blocks": blocks, "entities": []}
        OUT.mkdir(parents=True, exist_ok=True)
        data = b"\x0a" + text("") + payload(root)
        (OUT / f"{self.name}.nbt").write_bytes(gzip.compress(data, mtime=0))
        self.print_worth()

    def print_worth(self):
        # Two-block things count once
        count = Counter(b for b, p in self.blocks.values() if ("half", "upper") not in p and ("part", "head") not in p)
        planks = (count["oak_planks"] + 1.5 * count["oak_stairs"] + 0.5 * count["oak_slab"] + 2 * count["oak_door"]
                  + 3 * count["white_bed"] + 8 * count["chest"] + 4 * count["crafting_table"] + count["wall_torch"] / 8)
        known = {"air", "oak_log", "oak_planks", "oak_stairs", "oak_slab", "oak_door", "white_bed", "chest",
                 "crafting_table", "wall_torch", "cobblestone", "glass_pane"}
        assert set(count) <= known, f"no price for {set(count) - known}"
        print(self.name, self.size, dict(count))
        print("  worth: logs", count["oak_log"] + math.ceil(planks / 4), "| cobblestone", count["cobblestone"],
              "| glass", math.ceil(count["glass_pane"] * 6 / 16), "| wool", 3 * count["white_bed"],
              "| coal", math.ceil(count["wall_torch"] / 4))


def starter_hut():
    b = Building("starter_hut", 7, 8, 7)
    for x in range(7):
        for z in range(7):
            edge = x in (0, 6) or z in (0, 6)
            b.set(x, 0, z, "cobblestone" if edge else "oak_planks")
            if edge:
                for y in (1, 2, 3):
                    if x in (0, 6) and z in (0, 6):
                        b.set(x, y, z, "oak_log", axis="y")
                    else:
                        b.set(x, y, z, "oak_planks")
    # Roof: stairs going up from both sides to a ridge, with the front and back filled in
    for z in range(7):
        for i in range(3):
            b.set(i, 4 + i, z, "oak_stairs", facing="east", half="bottom", shape="straight", waterlogged="false")
            b.set(6 - i, 4 + i, z, "oak_stairs", facing="west", half="bottom", shape="straight", waterlogged="false")
            if z in (0, 6):
                for x in range(i + 1, 6 - i):
                    b.set(x, 4 + i, z, "oak_planks")
        b.set(3, 6, z, "oak_planks")
        b.set(3, 7, z, "oak_slab", type="bottom", waterlogged="false")
    windows = [(1, 2, 6), (5, 2, 6), (3, 2, 0), (3, 5, 0), (3, 5, 6)] + [(x, 2, z) for x in (0, 6) for z in (2, 3, 4)]
    for pos in windows:
        # The game connects the panes to the walls when the building is placed
        b.set(*pos, "glass_pane")
    for y, half in ((1, "lower"), (2, "upper")):
        b.set(3, y, 6, "oak_door", facing="north", half=half, hinge="left", open="false", powered="false")
    b.set(1, 1, 1, "white_bed", facing="north", part="head", occupied="false")
    b.set(1, 1, 2, "white_bed", facing="north", part="foot", occupied="false")
    b.set(5, 1, 1, "crafting_table")
    b.set(5, 1, 2, "chest", facing="west", type="single", waterlogged="false")
    b.set(3, 3, 1, "wall_torch", facing="south")
    b.set(3, 3, 5, "wall_torch", facing="north")
    b.save()


starter_hut()
