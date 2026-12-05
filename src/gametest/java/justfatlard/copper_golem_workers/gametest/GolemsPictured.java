package justfatlard.copper_golem_workers.gametest;

import java.util.UUID;

import justfatlard.copper_golem_workers.Library;
import justfatlard.copper_golem_workers.Owners;
import justfatlard.copper_golem_workers.ProgramScreen;
import justfatlard.copper_golem_workers.Programs;
import justfatlard.pandorical.api.PandoricalApi;
import justfatlard.pandorical.gametest.Pictures;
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
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.phys.Vec3;

/**
 * The README's pictures, taken with {@code -Ppictures}: a storage room's worth of golems, each knob
 * the colour of the program it runs and one still copper, sorting (`copper-golem-workers`); and the
 * program screen open on one of their programs, as blocks (`copper-golem-workers-screen`).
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
		Kit.passed("GolemsPictured");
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
