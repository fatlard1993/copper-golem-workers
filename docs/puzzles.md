# Golem puzzles

With [PvP Dimensions](https://github.com/fatlard1993/pvp-dimensions) on the server, golems have a game of their own: a room for each level, a job in it, and a copper golem to program to do the job. You may not do it yourself. Click anything in the room and you're told your golem has to.

![A puzzle room walled in copper grate, playing level 4, the pen: Foreman Pell at the left of the gallery, a barrel in the room, and a copper golem carrying wheat through the open gate of the sheep's fenced pen to their chest, with the game's bar above and "Level 4 of 8: The pen" below](../screenshots/golem_puzzles.jpg)

`/pvp play copper-golem-workers-justfatlard:golem_puzzles`, or **Play Golem puzzles** on this mod's page in the mod menu, starts the next level you haven't solved, in a room of your own. Your own things are kept safe until you leave.

**Foreman Pell** stands at the side of the room. The job is told in a line as a level starts; click him, whenever you like, for all of it, and for hints one at a time: the idea, then the words a program uses for it, then a program that does it. He can start the level over, take you to any level you've solved or the one after, and send you on once it's done.

Give the golem its program the usual way: sneak and right-click it with an empty hand, or `/golem program set` looking at it. You can show it with Record too: showing doesn't count, so when you finish the room goes back to how it was, and the level is solved once the golem has done the job. A level's golems are yours. The programs you write are kept among your own, and they come home with you.

| Level | The job | What it teaches |
|---|---|---|
| 1. Fetch | copper ingots from the barrel into the chest | `take`, `put`, `nearest` |
| 2. Lights on | keep the lamps lit for five seconds | `use`, and `wait`: a program goes round and round |
| 3. Two kinds | logs to the chest, cobblestone to the hopper | `if holding`, `else` |
| 4. The pen | wheat to the sheep's chest, the gate left shut on both sheep | the order of steps, gates |
| 5. Harvest | every carrot picked and in the chest | `break`, `grown` |
| 6. Shearing | three sheep's wool in the chest | holding a tool, `use on`, `pick up` |
| 7. Relay | iron through the chest in a fence to the far barrel | two golems, two programs |
| 8. The shop | the golem trades its diamond for your emerald | `on click with`, `clicker`, `give` |

Giving a golem a different program puts the room back as it was, whatever the last one did to it, so trying things costs nothing. **Start over** does the same with a fresh golem.

An admin can make a preset of it, under **From other mods** among the kinds of match, to play it together: the golems are whoever's who claims them first, and solving the last level wins it.
