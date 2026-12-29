"""
Makes all textures (16x16). Run from the project folder:  python3 -I tools/make_textures.py
"""
import random
from pathlib import Path

from PIL import Image, ImageDraw

OUT = Path("src/main/resources/assets/construction_mod/textures")
random.seed(7)

BLUE, GRID, EDGE, LINE = (38, 84, 158), (58, 106, 182), (22, 52, 108), (232, 242, 255)
SOFT = (128, 172, 232)
WOOD, WOOD_LINE, WOOD_DARK = (176, 140, 86), (140, 108, 62), (104, 78, 44)


def noise(color, amount=5):
    d = random.randint(-amount, amount)
    return tuple(max(0, min(255, c + d)) for c in color) + (255,)


def save(img, path):
    (OUT / path).parent.mkdir(parents=True, exist_ok=True)
    img.save(OUT / path)


def house(draw, x, y):
    """Small line drawing of a house, 7 wide and 7 high."""
    draw.line([(x, y + 3), (x + 3, y), (x + 6, y + 3)], fill=LINE)
    draw.rectangle([x + 1, y + 3, x + 5, y + 6], outline=LINE)
    draw.point([(x + 3, y + 5)], fill=LINE)


# 10 wide, 10 high: # = white, o = light blue
DRAWINGS = {
    "big_house": """
....##....
..######..
##########
.oooooooo.
.o#oo#oo#.
.oooooooo.
.########.
.#.####.#.
.###..###.
.###..###.""",
    "farm_house": """
...#......
..###.....
.#####....
#######...
.ooooo....
.oo.oo.#.#
.oo.oo####
.......#.#
o.o.o.o.o.
.o.o.o.o.o""",
    "castle": """
#.#....#.#
###....###
###....###
###.##.###
##########
##########
####..####
###....###
###....###
###....###""",
    "restaurant": """
#.#.#...##
#.#.#..###
#.#.#..###
#####..###
.###...###
..#....##.
..#.....#.
..#.....#.
..#.....#.
..#.....#.""",
    "well": """
....##....
..######..
##########
.#......#.
.#..o...#.
.#..o...#.
.#.###..#.
##########
#oo##oo##o
##########""",
    "storage_room": """
##########
#oooooooo#
#oooooooo#
####oo####
#oo####oo#
#oooooooo#
#oooooooo#
#oooooooo#
#oooooooo#
##########""",
    "stone_wall_gate": """
..#....#..
#.######.#
#.######.#
##########
####oo####
###o##o###
###o##o###
###o##o###
###o##o###
###o##o###""",
    "wooden_wall_gate": """
..#....#..
..#....#..
#.######.#
#o######o#
#o#o##o#o#
#o#o##o#o#
#o#o##o#o#
#o#o##o#o#
#o#o##o#o#
#o#o##o#o#""",
    "stone_wall": """
..........
##..##..##
##..##..##
##########
ooo#oooo#o
##########
o#oooo#ooo
##########
ooo#oooo#o
##########""",
    "stone_wall_corner": """
#.#.#.....
#####.....
#####.....
##.##.....
#####.#.#.
##########
#####ooooo
#####ooooo
##.##ooooo
##.##ooooo""",
    "wooden_wall": """
..........
#..#..#..#
#..#..#..#
#oo#oo#oo#
#oo#oo#oo#
#oo#oo#oo#
#oo#oo#oo#
#oo#oo#oo#
#oo#oo#oo#
##########""",
    "wooden_wall_corner": """
..#.......
.###......
#####.....
#...#.....
#o#o#.....
#####..#..
#ooo#oo#oo
#ooo#oo#oo
#ooo#oo#oo
##########""",
}


def paper(drawing):
    """A blueprint with one of the drawings above."""
    img = blueprint(False)
    for y, row in enumerate(drawing.split()):
        assert len(row) == 10, row
        for x, dot in enumerate(row):
            if dot != ".":
                img.putpixel((x + 3, y + 3), (LINE if dot == "#" else SOFT) + (255,))
    return img


def blueprint(with_house=True):
    img = Image.new("RGBA", (16, 16))
    d = ImageDraw.Draw(img)
    d.rectangle([2, 1, 13, 14], fill=BLUE, outline=EDGE)
    for x in range(3, 13):
        for y in range(2, 14):
            if x % 3 == 0 or y % 3 == 0:
                img.putpixel((x, y), GRID + (255,))
    # Rolled up top and bottom
    for y in (1, 14):
        d.line([(1, y), (14, y)], fill=(120, 164, 226))
        d.line([(1, y + 1 if y == 1 else y - 1), (14, y + 1 if y == 1 else y - 1)], fill=EDGE)
    if with_house:
        house(d, 4, 4)
    return img


def planks():
    img = Image.new("RGBA", (16, 16))
    for y in range(16):
        for x in range(16):
            seam = y % 4 == 3 or x == (4 if (y // 4) % 2 else 11)
            img.putpixel((x, y), noise(WOOD_LINE if seam else WOOD))
    return img


def table_side():
    img = planks()
    d = ImageDraw.Draw(img)
    d.rectangle([0, 0, 15, 2], fill=WOOD_DARK)
    d.line([(0, 0), (15, 0)], fill=(196, 160, 104))
    for x in (0, 15):
        d.line([(x, 0), (x, 15)], fill=WOOD_DARK)
    return img


def table_front():
    img = table_side()
    d = ImageDraw.Draw(img)
    # Two drawers
    for y in (4, 10):
        d.rectangle([2, y, 13, y + 4], fill=(160, 124, 72), outline=WOOD_DARK)
        d.line([(7, y + 2), (8, y + 2)], fill=(210, 210, 214))
    return img


def table_top():
    img = planks()
    d = ImageDraw.Draw(img)
    d.rectangle([0, 0, 15, 15], outline=WOOD_DARK)
    d.rectangle([2, 2, 12, 13], fill=BLUE, outline=EDGE)
    for x in range(3, 12):
        for y in range(3, 13):
            if x % 3 == 0 or y % 3 == 0:
                img.putpixel((x, y), GRID + (255,))
    house(d, 4, 4)
    # Pencil
    d.line([(14, 4), (14, 10)], fill=(228, 180, 48))
    d.point([(14, 11)], fill=(40, 40, 40))
    d.point([(14, 3)], fill=(220, 120, 130))
    return img


save(blueprint(False), "item/blueprint.png")
save(blueprint(), "item/blueprint_starter_hut.png")
for name, drawing in DRAWINGS.items():
    save(paper(drawing), f"item/blueprint_{name}.png")
save(table_side(), "block/drafting_table_side.png")
save(table_front(), "block/drafting_table_front.png")
save(table_top(), "block/drafting_table_top.png")
