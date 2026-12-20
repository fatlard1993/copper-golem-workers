package justfatlard.copper_golem_workers.gametest;

import java.lang.reflect.Method;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import justfatlard.copper_golem_workers.Library;
import justfatlard.copper_golem_workers.Owners;
import justfatlard.copper_golem_workers.ProgramScreen;
import justfatlard.copper_golem_workers.Programs;
import justfatlard.copper_golem_workers.puzzle.GolemPuzzles;
import justfatlard.pandorical.api.PandoricalApi;
import justfatlard.pandorical.gametest.Pictures;
import justfatlard.pvp_dimensions.arena.Arena;
import justfatlard.pvp_dimensions.arena.Arenas;
import justfatlard.pvp_dimensions.arena.Games;
import justfatlard.pvp_dimensions.arena.Levels;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.animal.golem.CopperGolem;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * The README's pictures, taken with {@code -Ppictures}: a storage room's worth of golems, each knob
 * the colour of the program it runs and one still copper, sorting (`copper-golem-workers`); and the
 * program screen open on one of their programs, as blocks (`copper-golem-workers-screen`); and the
 * golem puzzles played through PvP Dimensions, the pen's golem carrying wheat in through the gate it
 * opened (`golem_puzzles`).
 */
public final class GolemsPictured implements FabricClientGameTest {

	private static final double STEP = 1.7;

	@Override
	public void runTest(ClientGameTestContext context) {
		// Only a picture comes of this, so without -Ppictures its world is not built at all.
		if (!Pictures.wanted()) return;
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			TestServerContext server = world.getServer();
			TestServerConnection connection = world.getConnection();
			connection.waitForChunksRender();
			server.waitFor(s -> PandoricalApi.isContentReady(connection.getServerPlayer()));
			Pictures.stage(context, server, Pictures.MORNING);

			Vec3 centre = server.computeOnServer(s -> {
				ServerLevel level = s.overworld();
				ServerPlayer player = connection.getServerPlayer();
				BlockPos ground = Pictures.ground(level, player.getBlockX(), player.getBlockZ());
				Pictures.clearAround(level, ground, 10, 6);
				for (int x = -6; x <= 6; x++) {
					for (int z = -4; z <= 4; z++) level.setBlockAndUpdate(ground.offset(x, -1, z), Blocks.SPRUCE_PLANKS.defaultBlockState());
				}
				// A wall of chests behind, facing the camera, and the copper chest in the middle of them.
				for (int x = -4; x <= 4; x++) {
					for (int y = 0; y < 2; y++) {
						BlockPos at = ground.offset(x, y, 2);
						boolean copper = x == 0 && y == 0;
						level.setBlockAndUpdate(at, (copper ? Blocks.COPPER_CHEST.weathering().unaffected() : Blocks.CHEST)
							.defaultBlockState().setValue(ChestBlock.FACING, Direction.NORTH));
					}
				}

				// The camera looks along +z, low x on the right of the frame: laid out from high x, the
				// sorter in copper stands on the left and the programmed golems follow it.
				Vec3 at = Vec3.atBottomCenterOf(ground);
				Object[][] golems = {
					{null, null, Items.AIR},
					{"Cobble mover", DyeColor.ORANGE, Items.COBBLESTONE},
					{"Wheat in", DyeColor.LIME, Items.WHEAT},
					{"Lamps on", DyeColor.LIGHT_BLUE, Items.AIR},
				};
				double x = at.x + STEP * (golems.length - 1) / 2;
				for (Object[] made : golems) {
					CopperGolem golem = Kit.golem(level, BlockPos.containing(x, at.y, at.z));
					golem.snapTo(x, at.y, at.z, 180F, 0F);
					golem.setYHeadRot(180F);
					golem.setYBodyRot(180F);
					golem.setNoAi(true);
					golem.setAttached(Owners.OWNER, player.getUUID());
					golem.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack((net.minecraft.world.item.Item) made[2]));
					if (made[0] != null) {
						Library.Saved program = new Library.Saved(UUID.randomUUID(), (String) made[0], (DyeColor) made[1],
							made[0].equals("Cobble mover") ? cobbleMover(ground) : "use nearest #buttons\nwait 600\n");
						Library.put(player, program);
						Programs.assign(golem, program, golem.blockPosition());
					}
					x -= STEP;
				}
				return at;
			});
			context.waitTicks(20);
			server.runOnServer(s -> PandoricalApi.hud().hide(connection.getServerPlayer(), "pandorical:notices_badge"));

			Pictures.look(server, centre.add(0, 0.9, -3.8), centre.add(0, 0.9, 0.6));
			Pictures.settle(context, connection);
			System.out.println("[copper-golem-workers test] picture " + Pictures.shoot(context, connection, "copper-golem-workers").toAbsolutePath());

			// The screen, opened on the cobble mover from close by, so it is near enough to edit.
			server.runOnServer(s -> {
				ServerPlayer player = connection.getServerPlayer();
				CopperGolem mover = s.overworld().getEntitiesOfClass(CopperGolem.class, player.getBoundingBox().inflate(12),
					golem -> Programs.of(golem) != null && Programs.of(golem).program().name().equals("Cobble mover")).getFirst();
				ProgramScreen.open(player, mover);
			});
			context.waitTicks(20);
			System.out.println("[copper-golem-workers test] picture " + Pictures.shoot(context, connection, "copper-golem-workers-screen").toAbsolutePath());
		}
		puzzle(context);
		Kit.passed("GolemsPictured");
	}

	/** Where the puzzle tags its golems and sheep, as {@code Room.TAG} does. */
	private static final String PUZZLE = "copper-golem-workers.puzzle";
	private static final int THE_PEN = 4;

	/**
	 * The golem puzzles page's picture: the pen, started with {@code /pvp play} as a player would, its
	 * golem given the foreman's answer and caught carrying the wheat in through the gate it opened,
	 * with Foreman Pell at the side and the level on the scoreboard.
	 */
	private static void puzzle(ClientGameTestContext context) {
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			TestServerContext server = world.getServer();
			TestServerConnection connection = world.getConnection();
			connection.waitForChunksRender();
			server.waitFor(s -> PandoricalApi.isContentReady(connection.getServerPlayer()));

			// The pen opens once the three before it are solved; counted solved here rather than played.
			server.runOnServer(s -> {
				ServerPlayer player = connection.getServerPlayer();
				try {
					Method solve = Levels.class.getDeclaredMethod("solve", ServerPlayer.class, String.class, int.class);
					solve.setAccessible(true);
					for (int level = 1; level < THE_PEN; level++) solve.invoke(null, player, GolemPuzzles.ID, level);
				} catch (ReflectiveOperationException e) {
					throw new AssertionError("could not count the first levels solved", e);
				}
				Games.play(player, GolemPuzzles.ID, THE_PEN);
			});
			server.waitFor(s -> {
				Arena arena = Arenas.of(connection.getServerPlayer());
				return arena != null && arena.phase == Arena.Phase.LIVE && !golems(s, connection).isEmpty();
			}, 2400);
			context.waitTicks(20);

			// The camera hovers over the gallery, moved by the server: a /tp would be taken for leaving the arena.
			BlockPos gate = server.computeOnServer(s -> {
				ServerPlayer player = connection.getServerPlayer();
				BlockPos origin = origin(s, connection);
				player.getAbilities().mayfly = true;
				player.getAbilities().flying = true;
				player.onUpdateAbilities();
				PandoricalApi.hud().hide(player, "pandorical:notices_badge");
				aim(player, Vec3.atBottomCenterOf(origin.offset(6, 3, 11)), Vec3.atCenterOf(origin.offset(6, 0, 3)));
				return origin.offset(10, 0, 4);
			});
			// The foreman's welcome is open over it, and the test client starts with the HUD hidden.
			context.setScreen(() -> null);
			boolean hidden = context.computeOnClient(client -> client.gui.hud.isHidden());
			if (hidden) context.runOnClient(client -> client.gui.hud.toggle());
			Pictures.settle(context, connection);

			server.runOnServer(s -> {
				ServerPlayer player = connection.getServerPlayer();
				CopperGolem golem = golems(s, connection).getFirst();
				Library.Saved program = new Library.Saved(UUID.randomUUID(), "Feed the sheep", DyeColor.LIME,
					"take wheat from nearest barrel\nuse nearest oak_fence_gate\nput wheat into nearest chest\nuse nearest oak_fence_gate\n");
				Library.put(player, program);
				Programs.assign(golem, program, golem.blockPosition());
			});
			// Caught going in: the wheat in hand, the gate open behind it.
			server.waitFor(s -> {
				CopperGolem golem = golems(s, connection).getFirst();
				return golem.getMainHandItem().is(Items.WHEAT) && golem.level().getBlockState(gate).getValue(FenceGateBlock.OPEN)
					&& golem.getZ() < gate.getZ() + 1.0;
			}, 1200);
			// A spectator draws no hand, hotbar or hearts over the room; the level's line and bar stay.
			server.runOnServer(s -> connection.getServerPlayer().setGameMode(net.minecraft.world.level.GameType.SPECTATOR));
			context.setScreen(() -> null);
			System.out.println("[copper-golem-workers test] picture " + Pictures.shoot(context, connection, "golem_puzzles").toAbsolutePath());
			if (hidden) context.runOnClient(client -> client.gui.hud.toggle());
		}
	}

	private static BlockPos origin(net.minecraft.server.MinecraftServer server, TestServerConnection connection) {
		Arena arena = Arenas.of(connection.getServerPlayer());
		return arena.footprint().center(arena.surfaceY).offset(-6, 0, -4);
	}

	private static List<CopperGolem> golems(net.minecraft.server.MinecraftServer server, TestServerConnection connection) {
		ServerPlayer player = connection.getServerPlayer();
		Arena arena = Arenas.of(player);
		if (arena == null) return List.of();
		ServerLevel level = Arenas.level(server, arena);
		if (level == null) return List.of();
		return level.getEntitiesOfClass(CopperGolem.class, new AABB(origin(server, connection)).inflate(16),
			golem -> golem.entityTags().contains(PUZZLE));
	}

	/** The player stood at one place and looking at another, from eye height. */
	private static void aim(ServerPlayer player, Vec3 from, Vec3 at) {
		double dx = at.x - from.x;
		double dy = at.y - (from.y + player.getEyeHeight());
		double dz = at.z - from.z;
		float yaw = (float) -Math.toDegrees(Math.atan2(dx, dz));
		float pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
		player.teleportTo(player.level(), from.x, from.y, from.z, Set.of(), yaw, pitch, true);
	}

	/** Cobblestone from the copper chest to the chest at the end of the wall, when the button is pressed. */
	private static String cobbleMover(BlockPos ground) {
		BlockPos button = ground.offset(-5, 1, 2);
		BlockPos into = ground.offset(-4, 1, 2);
		return "when powered " + button.getX() + " " + button.getY() + " " + button.getZ() + "\n"
			+ "take cobblestone from nearest copper_chest\n"
			+ "put cobblestone into " + into.getX() + " " + into.getY() + " " + into.getZ() + "\n"
			+ "wait 20\n";
	}
}
