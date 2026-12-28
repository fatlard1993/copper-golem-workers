package justfatlard.copper_golem_workers.gametest;

import java.util.ArrayList;
import java.util.List;
import justfatlard.copper_golem_workers.Owners;
import justfatlard.copper_golem_workers.Programs;
import justfatlard.pandorical.gametest.Smoke;
import justfatlard.pandorical.program.Program;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.animal.cow.Cow;
import net.minecraft.world.entity.animal.golem.CopperGolem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.PressurePlateBlock;
import net.minecraft.world.level.block.WeatheringCopper;
import net.minecraft.world.level.block.state.properties.AttachFace;

import static justfatlard.copper_golem_workers.gametest.Kit.check;

/**
 * The conditions {@link Observations} leaves out, asked at night in the rain of a hurt, weathered golem, each
 * with a lever its yes flips and one its opposite must not; and beside them a walk onto a pressure plate, and
 * a program that runs only while a lever is on.
 */
public final class NightObservations implements FabricClientGameTest {
	private static final int EACH = 5;

	private record Setup(List<String> conditions, List<BlockPos> levers, List<BlockPos> opposites, BlockPos plate, BlockPos lever, BlockPos from, BlockPos to) {}

	@Override
	public void runTest(ClientGameTestContext context) {
		Smoke.run(context, Kit.MOD_ID, session -> {
			Kit.prepare(session);
			Kit.command(session, "time set midnight");
			Kit.command(session, "weather rain");
			session.waitTicks(120);
			Setup setup = Kit.ask(session, server -> {
				ServerLevel level = server.overworld();
				BlockPos center = Kit.yard(level, session.player().blockPosition().offset(40, 0, 40), 8, 5);
				BlockPos open = center.offset(-4, 0, 3);
				BlockPos shut = center.offset(-2, 0, 3);
				BlockPos on = center.offset(0, 0, 3);
				BlockPos off = center.offset(2, 0, 3);
				level.setBlockAndUpdate(open, Blocks.OAK_FENCE_GATE.defaultBlockState().setValue(FenceGateBlock.OPEN, true));
				level.setBlockAndUpdate(shut, Blocks.OAK_FENCE_GATE.defaultBlockState());
				lever(level, on, true);
				lever(level, off, false);
				Cow cow = EntityTypes.COW.create(level, EntitySpawnReason.COMMAND);
				cow.snapTo(center.getX() + 0.5, center.getY(), center.getZ() + 1.5, 0F, 0F);
				cow.setNoAi(true);
				level.addFreshEntity(cow);

				String name = session.player().getGameProfile().name();
				List<String> conditions = List.of(
					where(open) + " is open", "not " + where(shut) + " is open", "nearest oak_fence_gate is open",
					"powered " + where(on), "not powered " + where(off),
					"night", "not day", "raining", "hurt", "exposed",
					"weathered", "not oxidized", name + " near", "Nobody," + name + " near", "not Nobody near",
					"cow near", "zombie,cow near", "not monster near", "holding any", "not nearest chest is full");
				List<BlockPos> levers = new ArrayList<>();
				List<BlockPos> opposites = new ArrayList<>();
				List<String> lines = new ArrayList<>();
				for (int i = 0; i < conditions.size(); i++) {
					BlockPos lever = center.offset(-7 + i % 10, 0, i < 10 ? -5 : -3);
					levers.add(lever);
					opposites.add(lever.south());
					lever(level, lever, false);
					lever(level, lever.south(), false);
					String condition = conditions.get(i);
					lines.add("if " + condition + "\nuse " + where(lever) + "\nend\nif "
						+ (condition.startsWith("not ") ? condition.substring(4) : "not " + condition) + "\nuse " + where(lever.south()) + "\nend");
				}
				session.player().teleportTo(center.getX() + 0.5, center.getY(), center.getZ() + 0.5);
				for (int from = 0; from < conditions.size(); from += EACH) {
					CopperGolem golem = golem(session, level, center.offset(-5 + from / 2, 0, 0), String.join("\n", lines.subList(from, from + EACH)) + "\nwait 1200");
					golem.setWeatherState(WeatheringCopper.WeatherState.WEATHERED);
					golem.setHealth(golem.getMaxHealth() - 2F);
				}

				BlockPos plate = center.offset(7, 0, -5);
				level.setBlockAndUpdate(plate, Blocks.STONE_PRESSURE_PLATE.defaultBlockState());
				golem(session, level, center.offset(7, 0, 0), "walk to " + where(plate) + "\nwait 1200");

				BlockPos lever = center.offset(8, 0, 5);
				BlockPos from = center.offset(4, 0, 5);
				BlockPos to = center.offset(6, 0, 5);
				lever(level, lever, false);
				Kit.chest(level, from, new ItemStack(Items.BRICK, 5), new ItemStack(Items.STICK, 5), new ItemStack(Items.DIRT, 5));
				Kit.chest(level, to);
				golem(session, level, center.offset(5, 0, 4), "while powered " + where(lever) + "\ntake any from " + where(from) + "\nput any into " + where(to));
				return new Setup(conditions, levers, opposites, plate, lever, from, to);
			});

			session.waitTicks(200);
			check(Kit.ask(session, server -> moved(server.overworld(), setup.to())) == 0, "while powered ran with its lever off");
			Kit.ask(session, server -> {
				lever(server.overworld(), setup.lever(), true);
				return null;
			});
			check(Kit.waitFor(session, 1200, () -> Kit.ask(session, server -> moved(server.overworld(), setup.to())) == 15) > 0,
				"while powered did not run over and over: " + Kit.ask(session, server -> moved(server.overworld(), setup.to())) + " of 15 moved");
			Kit.ask(session, server -> {
				lever(server.overworld(), setup.lever(), false);
				return null;
			});
			session.waitTicks(100);
			Kit.ask(session, server -> {
				Kit.containerAt(server.overworld(), setup.from()).setItem(0, new ItemStack(Items.BRICK, 5));
				return null;
			});
			session.waitTicks(200);
			check(Kit.ask(session, server -> moved(server.overworld(), setup.to())) == 15, "while powered went on with its lever off again");
			check(Kit.ask(session, server -> server.overworld().getBlockState(setup.plate()).getValue(PressurePlateBlock.POWERED)), "walk to did not end on the pressure plate");

			Kit.waitFor(session, 2400, () -> Kit.ask(session, server -> setup.levers().stream().allMatch(at -> on(server.overworld(), at))));
			session.waitTicks(100);
			Kit.ask(session, server -> {
				List<String> wrong = new ArrayList<>();
				for (int i = 0; i < setup.levers().size(); i++) {
					if (!on(server.overworld(), setup.levers().get(i))) wrong.add(setup.conditions().get(i));
					if (on(server.overworld(), setup.opposites().get(i))) wrong.add("the opposite of " + setup.conditions().get(i));
				}
				check(wrong.isEmpty(), "these answered against the world: " + wrong);
				return null;
			});
			Kit.command(session, "weather clear");
		});
		Kit.passed("NightObservations");
	}

	private static CopperGolem golem(Smoke.Session session, ServerLevel level, BlockPos at, String text) {
		CopperGolem golem = Kit.golem(level, at);
		golem.setAttached(Owners.OWNER, session.player().getUUID());
		if (text.startsWith("if ")) golem.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.BRICK, 5));
		Program.Parsed parsed = Program.parse(text);
		check(parsed.ok(), "the test program does not parse: " + parsed.problems());
		Programs.assign(golem, parsed.program());
		return golem;
	}

	private static void lever(ServerLevel level, BlockPos at, boolean on) {
		level.setBlockAndUpdate(at, Blocks.LEVER.defaultBlockState().setValue(LeverBlock.FACE, AttachFace.FLOOR)
			.setValue(LeverBlock.FACING, Direction.NORTH).setValue(LeverBlock.POWERED, on));
	}

	private static boolean on(ServerLevel level, BlockPos at) {
		return level.getBlockState(at).getValue(LeverBlock.POWERED);
	}

	private static int moved(ServerLevel level, BlockPos to) {
		Container container = Kit.containerAt(level, to);
		return Kit.count(container, Items.BRICK) + Kit.count(container, Items.STICK) + Kit.count(container, Items.DIRT);
	}

	private static String where(BlockPos pos) {
		return pos.getX() + " " + pos.getY() + " " + pos.getZ();
	}
}
