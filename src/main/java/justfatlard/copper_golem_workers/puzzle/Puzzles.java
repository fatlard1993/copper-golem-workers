package justfatlard.copper_golem_workers.puzzle;

import java.util.List;
import java.util.UUID;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.animal.sheep.Sheep;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.RedstoneLampBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import org.jspecify.annotations.Nullable;

/**
 * The levels, easiest first, each teaching one more thing a program can say: taking and putting,
 * using a block and waiting, choosing, the order of steps, breaking, holding a tool, two golems at
 * once, and answering a click. Each level's last hint is a program that solves it, which the tests
 * run.
 */
final class Puzzles {
	private Puzzles() {}

	interface Build {
		void build(Room room, @Nullable UUID owner);
	}

	/** What each player is handed for a level, as it starts or as they arrive in it. */
	interface Outfit {
		void hand(ServerPlayer player);
	}

	interface Check {
		boolean holds(Room room, List<ServerPlayer> players);
	}

	/**
	 * One level.
	 *
	 * @param job     the task in a few words, kept in view
	 * @param task    what the foreman asks for, when clicked
	 * @param hints   asked for one at a time: the idea, then the words, then a program that does it
	 * @param answers the programs that solve it, one for each golem it builds, in the order built
	 * @param hold    seconds the check must hold without a break before it counts
	 * @param stand   where the player is set down, east and south of the room's corner
	 * @param outfit  what each player is handed for it, or null for nothing
	 */
	record Puzzle(String name, String job, String task, List<String> hints, List<String> answers, int hold, int[] stand, Build build, Check solved,
			@Nullable Outfit outfit) {}

	/** The gallery spot most levels set the player down on, in the middle of the south side. */
	private static final int[] GALLERY = {6, 7};

	static final List<Puzzle> ALL = List.of(
		new Puzzle("Fetch", "Have the golem move the copper to the chest",
			"The barrel has sixteen copper ingots in it, and they belong in the chest. You can't move them yourself in here: your golem has to."
				+ " Sneak and right-click it with an empty hand to give it a program.",
			List.of(
				"A program is a list of steps. The golem does them in order, then starts again from the top. This one needs two: take, then put.",
				"Taking is written take <item> from <where>, and putting is put <item> into <where>. A place can be nearest barrel, or nearest chest.",
				"Two lines do it:\ntake copper_ingot from nearest barrel\nput copper_ingot into nearest chest"),
			List.of("take copper_ingot from nearest barrel\nput copper_ingot into nearest chest"),
			0, GALLERY,
			(room, owner) -> {
				room.container(3, 2, Blocks.BARREL, new ItemStack(Items.COPPER_INGOT, 16));
				room.container(9, 2, Blocks.CHEST);
				room.golem(6, 4, owner);
			},
			(room, players) -> room.count(9, 2, Items.COPPER_INGOT) >= 16, null),

		new Puzzle("Lights on", "Have the golem keep the lamps lit",
			"The lamps light while the lever is on. A golem flips a lever by using it. Keep the lamps lit for five seconds.",
			List.of(
				"use nearest lever flips it. But a program goes round and round: on, off, on, off.",
				"After flipping it on, make the golem stand still a good long while. wait counts in ticks, twenty to a second, up to 1200.",
				"use nearest lever\nwait 1200"),
			List.of("use nearest lever\nwait 1200"),
			5, GALLERY,
			(room, owner) -> {
				room.set(6, 0, 2, Blocks.LEVER.defaultBlockState().setValue(LeverBlock.FACE, AttachFace.FLOOR));
				room.set(5, 0, 2, Blocks.REDSTONE_LAMP);
				room.set(7, 0, 2, Blocks.REDSTONE_LAMP);
				room.golem(6, 5, owner);
			},
			(room, players) -> lit(room.level().getBlockState(room.at(5, 0, 2))) && lit(room.level().getBlockState(room.at(7, 0, 2))), null),

		new Puzzle("Two kinds", "Logs to the chest, cobblestone to the hopper",
			"The barrel holds logs and cobblestone, all mixed up. Logs go in the chest, cobblestone in the hopper. Your golem has to look at what it carries.",
			List.of(
				"take any from nearest barrel takes whatever comes first. Then the golem has to choose where it goes.",
				"if holding #logs runs the lines under it only while the golem holds a log, and else runs the lines under it otherwise. end closes it.",
				"take any from nearest barrel\nif holding #logs\n  put any into nearest chest\nelse\n  put any into nearest hopper\nend"),
			List.of("take any from nearest barrel\nif holding #logs\n  put any into nearest chest\nelse\n  put any into nearest hopper\nend"),
			0, GALLERY,
			(room, owner) -> {
				room.container(6, 1, Blocks.BARREL, new ItemStack(Items.OAK_LOG, 8), new ItemStack(Items.COBBLESTONE, 8),
					new ItemStack(Items.BIRCH_LOG, 4), new ItemStack(Items.COBBLESTONE, 4));
				room.container(2, 4, Blocks.CHEST);
				room.container(10, 4, Blocks.HOPPER);
				room.golem(6, 4, owner);
			},
			(room, players) -> room.count(2, 4, Items.OAK_LOG) == 8 && room.count(2, 4, Items.BIRCH_LOG) == 4
				&& room.count(10, 4, Items.COBBLESTONE) == 12 && room.count(2, 4, Items.COBBLESTONE) == 0, null),

		new Puzzle("The pen", "Wheat to the pen's chest, gate shut after",
			"The sheep in the pen are hungry. Get the wheat from the barrel into the chest in their pen, and leave the gate shut with both sheep inside.",
			List.of(
				"A golem can't get through a shut gate, so it can't get to the chest behind one. It has to open the gate, go in, and shut it again.",
				"use nearest oak_fence_gate opens the gate, or shuts it. The order is the trick: take, open, put, shut.",
				"take wheat from nearest barrel\nuse nearest oak_fence_gate\nput wheat into nearest chest\nuse nearest oak_fence_gate"),
			List.of("take wheat from nearest barrel\nuse nearest oak_fence_gate\nput wheat into nearest chest\nuse nearest oak_fence_gate"),
			0, GALLERY,
			(room, owner) -> {
				for (int east = 8; east <= 12; east++) room.set(east, 0, 4, east == 10
					? Blocks.OAK_FENCE_GATE.defaultBlockState().setValue(FenceGateBlock.FACING, net.minecraft.core.Direction.SOUTH)
					: Blocks.OAK_FENCE.defaultBlockState());
				for (int south = 0; south < 4; south++) room.set(8, 0, south, Blocks.OAK_FENCE);
				room.container(11, 1, Blocks.CHEST);
				room.container(3, 2, Blocks.BARREL, new ItemStack(Items.WHEAT, 8));
				// At home in the pen's far corner, as far as the gate and no farther: one that strolled out while
				// the golem had it open could not be brought back, and the level could not be won.
				room.creature(EntityTypes.SHEEP, 10, 1).setHomeTo(room.at(12, 0, 0), 4);
				room.creature(EntityTypes.SHEEP, 11, 2).setHomeTo(room.at(12, 0, 0), 4);
				room.golem(5, 5, owner);
			},
			(room, players) -> room.count(11, 1, Items.WHEAT) >= 8
				&& !room.level().getBlockState(room.at(10, 0, 4)).getValue(FenceGateBlock.OPEN)
				&& room.within(Sheep.class, 9, 0, 12, 3).size() == 2, null),

		new Puzzle("Harvest", "Have the golem put the carrots in the chest",
			"The carrots are ready to pick. Have your golem pick every one and put the carrots in the chest.",
			List.of(
				"break breaks a block, and what drops from it lands in the golem's hand. nearest grown carrots is the nearest carrot plant that is ready.",
				"Break one, put what it holds in the chest, and the program starting again from the top does the rest.",
				"break nearest grown carrots\nput any into nearest chest"),
			List.of("break nearest grown carrots\nput any into nearest chest"),
			0, GALLERY,
			(room, owner) -> {
				for (int east = 3; east <= 9; east++) {
					room.set(east, -1, 1, Blocks.FARMLAND.defaultBlockState().setValue(BlockStateProperties.MOISTURE, 7));
					room.set(east, 0, 1, Blocks.CARROTS.defaultBlockState().setValue(CropBlock.AGE, CropBlock.MAX_AGE));
				}
				room.container(6, 4, Blocks.CHEST);
				room.golem(6, 5, owner);
			},
			(room, players) -> {
				for (int east = 3; east <= 9; east++) if (room.level().getBlockState(room.at(east, 0, 1)).is(Blocks.CARROTS)) return false;
				return room.count(6, 4, Items.CARROT) >= 7;
			}, null),

		new Puzzle("Shearing", "All the sheep's wool into the chest",
			"Three sheep, and one pair of shears in the barrel. Get their wool into the chest.",
			List.of(
				"A golem uses what it holds. Holding shears, use on nearest sheep shears one, and the wool falls to the floor.",
				"A golem holds one thing at a time. Put the shears back before you pick up #wool, then put the wool in the chest.",
				"take shears from nearest barrel\nuse on nearest sheep\nput shears into nearest barrel\npick up #wool\nput any into nearest chest"),
			List.of("take shears from nearest barrel\nuse on nearest sheep\nput shears into nearest barrel\npick up #wool\nput any into nearest chest"),
			0, GALLERY,
			(room, owner) -> {
				room.container(2, 1, Blocks.BARREL, new ItemStack(Items.SHEARS));
				room.container(10, 1, Blocks.CHEST);
				room.creature(EntityTypes.SHEEP, 4, 3);
				room.creature(EntityTypes.SHEEP, 6, 2);
				room.creature(EntityTypes.SHEEP, 8, 3);
				room.golem(6, 5, owner);
			},
			(room, players) -> room.within(Sheep.class, 0, 0, Room.WIDTH - 1, Room.DEPTH - 1).stream().allMatch(Sheep::isSheared)
				&& woolIn(room, 10, 1) >= 3, null),

		new Puzzle("Relay", "Pass the iron on to the far barrel",
			"Two golems, with a fence between them. The iron in the barrel on your side has to reach the barrel on the far side, and the only way through is the chest in the fence.",
			List.of(
				"Each golem runs its own program. Give them different ones: one carries to the chest, the other carries on from it.",
				"A golem's nearest is only what it can get to, so the far barrel is never nearest for the golem on your side, nor yours for the far one.",
				"Your side:\ntake any from nearest barrel\nput any into nearest chest\nThe far side:\ntake any from nearest chest\nput any into nearest barrel"),
			List.of("take any from nearest barrel\nput any into nearest chest", "take any from nearest chest\nput any into nearest barrel"),
			0, new int[] {5, 6},
			(room, owner) -> {
				for (int south = 0; south < Room.DEPTH; south++) room.set(6, 0, south, south == 4 ? Blocks.AIR : Blocks.OAK_FENCE);
				room.container(6, 4, Blocks.CHEST);
				room.container(2, 4, Blocks.BARREL, new ItemStack(Items.IRON_INGOT, 16));
				room.container(10, 4, Blocks.BARREL);
				room.golem(3, 4, owner);
				room.golem(7, 6, owner);
			},
			(room, players) -> room.count(10, 4, Items.IRON_INGOT) >= 16, null),

		new Puzzle("The shop", "Trade your emerald for the golem's diamond",
			"You have an emerald, and the barrel has a diamond. Teach your golem to trade: when you right-click it holding the emerald,"
				+ " it takes it, keeps it in the chest, and hands you the diamond.",
			List.of(
				"on click with emerald, down to its end, holds the lines that run when somebody right-clicks the golem holding an emerald."
					+ " Inside, clicker is whoever clicked.",
				"take emerald from clicker takes it out of your hand, and give diamond to clicker hands the diamond over."
					+ " The golem's hand has to be empty to take anything.",
				"on click with emerald\n  take emerald from clicker\n  put emerald into nearest chest\n  take diamond from nearest barrel\n  give diamond to clicker\nend"),
			List.of("on click with emerald\n  take emerald from clicker\n  put emerald into nearest chest\n  take diamond from nearest barrel\n  give diamond to clicker\nend"),
			0, GALLERY,
			(room, owner) -> {
				room.container(9, 2, Blocks.BARREL, ofTheRoom(Items.DIAMOND));
				room.container(3, 2, Blocks.CHEST);
				room.golem(6, 4, owner);
			},
			(room, players) -> room.count(3, 2, Items.EMERALD) >= 1
				&& players.stream().anyMatch(player -> player.getInventory().contains(stack -> stack.is(Items.DIAMOND))),
			player -> {
				if (!player.getInventory().contains(stack -> stack.is(Items.EMERALD))) player.getInventory().add(ofTheRoom(Items.EMERALD));
			})
	);

	/** Whether a player is in the pen with its gate shut, which they may not open: the golem shut it on them. */
	static boolean shutIn(Room room, ServerPlayer player) {
		BlockState gate = room.level().getBlockState(room.at(10, 0, 4));
		return gate.is(Blocks.OAK_FENCE_GATE) && !gate.getValue(FenceGateBlock.OPEN) && room.within(ServerPlayer.class, 9, 0, 12, 3).contains(player);
	}

	private static final String OF_THE_ROOM = "copper_golem_workers_puzzle";

	/** One of an item that is the level's and not the player's, marked so {@link #takeBack} finds it on them. */
	private static ItemStack ofTheRoom(Item item) {
		ItemStack stack = new ItemStack(item);
		CompoundTag mark = new CompoundTag();
		mark.putBoolean(OF_THE_ROOM, true);
		stack.set(DataComponents.CUSTOM_DATA, CustomData.of(mark));
		return stack;
	}

	/** Takes the level's own items off a player, leaving theirs. */
	static void takeBack(ServerPlayer player) {
		player.getInventory().clearOrCountMatchingItems(stack -> {
			CustomData data = stack.get(DataComponents.CUSTOM_DATA);
			return data != null && data.copyTag().contains(OF_THE_ROOM);
		}, false, -1, player.inventoryMenu.getCraftSlots());
	}

	private static boolean lit(BlockState state) {
		return state.is(Blocks.REDSTONE_LAMP) && state.getValue(RedstoneLampBlock.LIT);
	}

	private static int woolIn(Room room, int east, int south) {
		if (!(room.level().getBlockEntity(room.at(east, 0, south)) instanceof net.minecraft.world.Container container)) return 0;
		int total = 0;
		for (int slot = 0; slot < container.getContainerSize(); slot++) {
			ItemStack stack = container.getItem(slot);
			if (stack.is(ItemTags.WOOL)) total += stack.getCount();
		}
		return total;
	}
}
