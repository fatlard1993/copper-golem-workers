#!/usr/bin/env python3
"""Generate Copper Golem Workers' mod menu icon: a copper golem with its rod painted a program's
colour, beside the program it runs, block by block.

Usage: python3 generate_icon.py [path/to/minecraft.jar]
"""

from icon_scene import INK, SIZE, STILL, Front, bright, grass, own, vanilla

MOD = "copper-golem-workers-justfatlard"
BACKDROP = (30, 36, 52)
BLUE, ORANGE, GREEN, WHITE = (74, 144, 226), (240, 160, 40), (90, 190, 90), (255, 255, 255)
LAWN = 18
# The program: colour, item, indent and width of each block of it.
PROGRAM = (
    (BLUE, "iron_pickaxe", 0, 48),
    (ORANGE, "raw_copper", 8, 44),
    (ORANGE, "wheat", 8, 44),
    (GREEN, "hopper", 0, 48),
)
COPPER_GOLEM = [
    (
        (0, -5, 0),
        STILL,
        [((0, 15), (-4, -6, -3), (8, 6, 6))],
        [
            (
                (0, -6, 0),
                STILL,
                [
                    ((0, 0), (-4, -5, -5), (8, 5, 10)),
                    ((56, 0), (-1, -2, -6), (2, 3, 2)),
                    ((37, 8), (-1, -9, -1), (2, 4, 2)),
                    ((37, 0), (-2, -13, -2), (4, 4, 4)),
                ],
            ),
            ((-4, -6, 0), STILL, [((36, 16), (-3, -1, -2), (3, 10, 4))]),
            ((4, -6, 0), STILL, [((50, 16), (0, -1, -2), (3, 10, 4))]),
        ],
    ),
    ((0, -5, 0), STILL, [((0, 27), (-4, 0, -2), (4, 5, 4)), ((16, 27), (0, 0, -2), (4, 5, 4))]),
]


def draw_golem(scene):
    scene.begin()
    skin, eyes = (vanilla("entity/copper_golem/" + name) for name in ("copper_golem", "copper_golem_eyes"))
    rod = own(MOD + "/textures/entity/rod/light_blue.png")
    scene.creature(0, 0, 0, 0, 1.0, bright(skin, 1.08), COPPER_GOLEM, feet=0)
    scene.nudge = 0.02
    scene.creature(0, 0, 0, 0, 1.0, eyes, COPPER_GOLEM, feet=0, light=1.1)
    scene.creature(0, 0, 0, 0, 1.0, rod, COPPER_GOLEM, feet=0)
    scene.nudge = 0.0
    scene.outline()


def draw_lawn(scene):
    _, turf_side = grass()
    top = SIZE - LAWN
    for x in range(SIZE):
        scene.pixels[top - 1][x] = INK
        for y in range(top, SIZE):
            scene.pixels[y][x] = turf_side[(y - top) // 2 % 16][x // 2 % 16]


def draw_program(scene):
    for line, (colour, item, indent, width) in enumerate(PROGRAM):
        left, top = 74 + indent, 8 + 25 * line
        right, bottom = left + width, top + 24
        scene.rectangle(left, top, right, bottom, colour, border=1)
        scene.rectangle(left, top, right, top + 2, tuple(min(255, c + 45) for c in colour))
        scene.rectangle(left, bottom - 2, right, bottom, tuple(int(c * 0.7) for c in colour))
        scene.rectangle(left + 6, bottom, left + 14, bottom + 3, colour)
        scene.sprite(vanilla("item/" + item), left + 4, top + 4, 1, outlined=False)
        scene.rectangle(left + 24, top + 10, right - 6, top + 14, WHITE)


def main():
    scene = Front(68, 36, 110, BACKDROP)
    draw_golem(scene)
    draw_lawn(scene)
    draw_program(scene)
    scene.save(MOD)


if __name__ == "__main__":
    main()
