package justfatlard.copper_golem_workers.gametest;

import static justfatlard.copper_golem_workers.gametest.Kit.check;

import java.util.List;
import java.util.Map;
import justfatlard.copper_golem_workers.LeftAlone;
import justfatlard.copper_golem_workers.Owners;
import justfatlard.copper_golem_workers.ProgramScreen;
import justfatlard.pandorical.api.PandoricalApi;
import justfatlard.pandorical.gametest.Smoke;
import justfatlard.pandorical.protocol.ScreenActionC2S;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.animal.golem.CopperGolem;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * A double chest, a copper chest and an area put on the list from the screen, by clicks: the golem sorts
 * everything around them and touches none of them, until each is taken off. A stack in hand when its chest
 * goes on the list still ends up somewhere. The list is there after the world is opened again, and says
 * nothing about another dimension.
 */
public final class LeavesAlone implements FabricClientGameTest {
	private static final int GIVE_UP = 4000;

	@Override
	public void runTest(ClientGameTestContext context) {
		Smoke.run(context, Kit.MOD_ID, session -> sorting(context, session));
		if (Smoke.full()) reopened(context);
		Kit.passed("LeavesAlone");
	}

	private static void sorting(ClientGameTestContext context, Smoke.Session session) {
		Kit.prepare(session);
		BlockPos center = Kit.ask(session, server -> Kit.yard(server.overworld(), session.player().blockPosition().offset(0, 0, 40), 7, 4));
		// The chests left alone are the nearer ones, so a golem that sorts them does so first.
		BlockPos right = center.offset(2, 0, -3), left = center.offset(3, 0, -3), open = center.offset(5, 0, -3);
		BlockPos kept = center.offset(-2, 0, -3), source = center.offset(-5, 0, -3);
		BlockPos low = center.offset(-6, -1, 3), high = center.offset(-4, 1, 2);
		CopperGolem golem = Kit.ask(session, server -> {
			ServerLevel level = server.overworld();
			var half = Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, Direction.SOUTH);
			level.setBlockAndUpdate(left, half.setValue(ChestBlock.TYPE, ChestType.LEFT));
			level.setBlockAndUpdate(right, half.setValue(ChestBlock.TYPE, ChestType.RIGHT));
			Kit.containerAt(level, left).setItem(0, new ItemStack(Items.COBBLESTONE));
			Kit.chest(level, open, new ItemStack(Items.COBBLESTONE));
			Kit.copperChest(level, kept, new ItemStack(Items.COBBLESTONE, 10));
			Kit.copperChest(level, source, new ItemStack(Items.COBBLESTONE, 20));
			lay(level, center.offset(-4, 0, 2), 2);
			lay(level, center.offset(-3, 0, 2), 3);
			CopperGolem made = Kit.golem(level, center);
			made.setAttached(Owners.OWNER, session.player().getUUID());
			made.setNoAi(true);
			made.setOnGround(true);
			session.player().teleportTo(center.getX() + 0.5, center.getY(), center.getZ() + 2.5);
			return made;
		});

		session.waitTicks(20);
		check(Kit.ask(session, server -> server.overworld().getEntity(golem.getUUID()) == golem), "the golem stands where nothing is loaded");
		open(session, golem);
		press(session, "leave:chest");
		click(session, center.below());
		check(Kit.ask(session, server -> ProgramScreen.pointing(session.player())), "a click on the floor was taken for a chest");
		session.waitTicks(10);
		click(session, left);
		check(all(session).size() == 1, "a chest clicked is not on the list: " + all(session));
		session.waitTicks(10);
		press(session, "leave:chest");
		click(session, kept);
		session.waitTicks(10);
		press(session, "leave:area");
		click(session, low);
		click(session, low);
		check(Kit.ask(session, server -> ProgramScreen.pointing(session.player())), "one click, sent for both hands, was both corners");
		session.waitTicks(10);
		click(session, high);
		check(all(session).size() == 3, "three things clicked, and on the list: " + all(session));
		session.waitTicks(20);
		context.takeScreenshot(TestScreenshotOptions.of("copper-golem-workers-leave-alone").withSize(1280, 720).disableCounterPrefix());

		Kit.ask(session, server -> {
			ServerLevel level = server.overworld();
			for (BlockPos half : List.of(left, right)) {
				check(LeftAlone.covers(level, golem, half, level.getBlockState(half)), "one half of the double chest is not left alone: " + half);
			}
			for (BlockPos in : List.of(low, high, center.offset(-5, 0, 2), center.offset(-6, 1, 2), center.offset(-4, -1, 3))) {
				check(LeftAlone.covers(level, golem, in), "a block of the area is not left alone: " + in);
			}
			for (BlockPos out : List.of(low.west(), low.below(), low.south(), high.east(), high.above(), high.north())) {
				check(!LeftAlone.covers(level, golem, out), "a block beside the area is left alone: " + out);
			}
			ServerLevel nether = server.getLevel(Level.NETHER);
			check(nether != null && !LeftAlone.covers(nether, golem, low) && !LeftAlone.covers(nether, golem, left), "the same place in the Nether is left alone too");
			golem.setNoAi(false);
			return null;
		});

		int took = Kit.waitFor(session, GIVE_UP, () -> cobble(session, open) == 24);
		check(took > 0, "what was not left alone was not sorted: " + cobble(session, open) + " of 24");
		session.waitTicks(400);
		check(cobble(session, left) + cobble(session, right) == 1, "a double chest left alone was put in or taken from");
		check(cobble(session, kept) == 10, "a copper chest left alone was taken from: " + cobble(session, kept) + " of 10 left");
		check(lying(session, center) == 2, "what lies in an area left alone was picked up, or put there: " + lying(session, center));

		// The copper chest, then the area, off the list.
		open(session, golem);
		press(session, "unleave:" + entry(session, kept).id());
		press(session, "unleave:" + entry(session, low).id());
		press(session, "close");
		int again = Kit.waitFor(session, GIVE_UP, () -> cobble(session, open) == 36);
		check(again > 0, "taken off the list, the copper chest and the area were not sorted: " + cobble(session, open) + " of 36");
		check(cobble(session, left) + cobble(session, right) == 1, "the chest still on the list was sorted with them");

		// A stack on its way to a chest when that chest goes on the list.
		BlockPos diamonds = center.offset(7, 0, 0);
		Kit.ask(session, server -> {
			Kit.chest(server.overworld(), diamonds, new ItemStack(Items.DIAMOND));
			Kit.containerAt(server.overworld(), source).setItem(0, new ItemStack(Items.DIAMOND, 5));
			return null;
		});
		// In the tick it is seen walking there, so that it has chosen the chest and has yet to reach it.
		int walking = Kit.waitFor(session, GIVE_UP, () -> {
			if (!golem.getMainHandItem().is(Items.DIAMOND) || golem.blockPosition().closerThan(diamonds, 4)) return false;
			if (!isBoundFor(golem, diamonds)) return false;
			ProgramScreen.open(session.player(), golem);
			press(session.player(), "leave:chest");
			click(session.player(), diamonds);
			return LeftAlone.covers((ServerLevel) golem.level(), golem, diamonds);
		});
		check(walking > 0, "the golem never set out with the diamonds, or their chest did not go on the list");
		session.waitTicks(5);
		check(Kit.ask(session, server -> !isBoundFor(golem, diamonds)), "the golem did not turn round from a chest put on the list");
		session.waitTicks(10);
		press(session, "close");
		int home = Kit.waitFor(session, GIVE_UP, () -> golem.getMainHandItem().isEmpty()
			&& List.of(open, source, kept).stream().mapToInt(at -> Kit.count(Kit.containerAt((ServerLevel) golem.level(), at), Items.DIAMOND)).sum() == 5);
		check(home > 0, "the diamonds found no other place: it holds " + Kit.ask(session, server -> golem.getMainHandItem().toString()));
		check(Kit.ask(session, server -> Kit.count(Kit.containerAt(server.overworld(), diamonds), Items.DIAMOND)) == 1, "they went in the chest left alone");
		Kit.said("sorted around what is left alone in " + took + " ticks, and that too in " + again + " once off the list");
	}

	private static void reopened(ClientGameTestContext context) {
		BlockPos corner = new BlockPos(3, 70, -5);
		TestWorldSave save;
		LeftAlone.Entry[] before = new LeftAlone.Entry[1];
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			world.getConnection().waitForChunksRender();
			world.getServer().waitFor(server -> PandoricalApi.isAvailable(world.getConnection().getServerPlayer()));
			world.getServer().runOnServer(server -> {
				ServerPlayer player = world.getConnection().getServerPlayer();
				CopperGolem golem = Kit.golem(server.overworld(), player.blockPosition());
				golem.setAttached(Owners.OWNER, player.getUUID());
				golem.setNoAi(true);
				ProgramScreen.open(player, golem);
				press(player, "leave:area");
				click(player, corner);
			});
			context.waitTicks(10);
			world.getServer().runOnServer(server -> {
				click(world.getConnection().getServerPlayer(), corner.offset(4, 2, 9));
				check(LeftAlone.all(server.overworld()).size() == 1, "the area is not on the list to be saved");
				before[0] = LeftAlone.all(server.overworld()).getFirst();
			});
			context.waitTicks(40);
			save = world.getWorldSave();
		}
		context.waitTicks(10);
		try (TestSingleplayerContext world = save.open()) {
			world.getConnection().waitForChunksRender();
			world.getServer().runOnServer(server -> check(LeftAlone.all(server.overworld()).equals(List.of(before[0])),
				"after the world was opened again the list is " + LeftAlone.all(server.overworld()) + ", not " + before[0]));
			context.waitTicks(40);
		}
		context.waitTicks(10);
	}

	private static void lay(ServerLevel level, BlockPos at, int count) {
		ItemEntity item = new ItemEntity(level, at.getX() + 0.5, at.getY() + 0.1, at.getZ() + 0.5, new ItemStack(Items.COBBLESTONE, count), 0, 0, 0);
		level.addFreshEntity(item);
	}

	private static int lying(Smoke.Session session, BlockPos center) {
		return Kit.ask(session, server -> server.overworld().getEntitiesOfClass(ItemEntity.class, new net.minecraft.world.phys.AABB(center).inflate(9)).stream()
			.mapToInt(item -> item.getItem().getCount()).sum());
	}

	private static boolean isBoundFor(CopperGolem golem, BlockPos chest) {
		return golem.getBrain().getMemory(MemoryModuleType.WALK_TARGET).filter(to -> to.getTarget().currentBlockPosition().closerThan(chest, 1.5)).isPresent();
	}

	private static int cobble(Smoke.Session session, BlockPos at) {
		return Kit.ask(session, server -> Kit.count(Kit.containerAt(server.overworld(), at), Items.COBBLESTONE));
	}

	private static List<LeftAlone.Entry> all(Smoke.Session session) {
		return Kit.ask(session, server -> LeftAlone.all(server.overworld()));
	}

	private static LeftAlone.Entry entry(Smoke.Session session, BlockPos at) {
		return all(session).stream().filter(entry -> entry.holds(at)).findFirst().orElseThrow(() -> new AssertionError("nothing on the list holds " + at));
	}

	private static void open(Smoke.Session session, CopperGolem golem) {
		Kit.ask(session, server -> {
			ServerPlayer player = session.player();
			// Hovering: standing by the golem, they pick up whatever it was standing beside.
			player.setNoGravity(true);
			player.teleportTo(golem.getX(), golem.getY() + 4, golem.getZ() + 1.5);
			ProgramScreen.open(player, golem);
			return null;
		});
	}

	private static void press(Smoke.Session session, String component) {
		Kit.ask(session, server -> {
			press(session.player(), component);
			return null;
		});
	}

	private static void press(ServerPlayer player, String component) {
		String screen = PandoricalApi.screensImpl().openScreenId(player.getUUID());
		check(screen != null, "the program screen is not open for " + component);
		PandoricalApi.screensImpl().handleAction(player, new ScreenActionC2S(screen, component, "click", Map.of()));
	}

	private static void click(Smoke.Session session, BlockPos at) {
		Kit.ask(session, server -> {
			click(session.player(), at);
			return null;
		});
	}

	private static void click(ServerPlayer player, BlockPos at) {
		UseBlockCallback.EVENT.invoker().interact(player, player.level(), InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(at), Direction.UP, at, false));
	}
}
