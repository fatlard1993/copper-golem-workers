package justfatlard.copper_golem_workers.gametest;

import java.util.Map;

import justfatlard.copper_golem_workers.Library;
import justfatlard.copper_golem_workers.Owners;
import justfatlard.copper_golem_workers.ProgramScreen;
import justfatlard.copper_golem_workers.program.Program;
import justfatlard.copper_golem_workers.Programs;
import justfatlard.copper_golem_workers.Rods;
import justfatlard.pandorical.api.PandoricalApi;
import justfatlard.pandorical.gametest.Smoke;
import justfatlard.pandorical.protocol.ScreenActionC2S;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.animal.golem.CopperGolem;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeverBlock;

import static justfatlard.copper_golem_workers.gametest.Kit.check;

/**
 * Its owner works the program screen as the client's buttons and boxes would. Sort, chosen at first,
 * cannot be changed or deleted. A new program gets a take and a put from the blocks view's verbs, their
 * places typed into fields, and a {@code when powered} line on a lever, which goes first however late it
 * was added; a line typed wrong cannot be saved or run. Named, coloured and run, it is kept in the
 * player's library, the golem runs it and wears its colour, and saving it again reaches the golem. A
 * copy of Sort is a sorter of the player's own. Then the golem waits: nothing moves until the lever
 * goes on, then one run moves one stack, and the second stack stays put until the next pulse.
 */
public final class ScreenAndTrigger implements FabricClientGameTest {

	@Override
	public void runTest(ClientGameTestContext context) {
		Smoke.run(context, Kit.MOD_ID, session -> {
			Kit.prepare(session);
			Object[] setup = Kit.ask(session, server -> {
				ServerLevel level = server.overworld();
				ServerPlayer player = session.player();
				BlockPos center = Kit.yard(level, player.blockPosition().offset(0, 0, 40), 5, 3);
				BlockPos from = center.offset(-2, 0, -2);
				BlockPos into = center.offset(2, 0, -2);
				BlockPos lever = center.offset(0, 0, 3);
				Kit.chest(level, from, new ItemStack(Items.COBBLESTONE, 64), new ItemStack(Items.COBBLESTONE, 64));
				Kit.chest(level, into);
				level.setBlockAndUpdate(lever.below(), Blocks.STONE.defaultBlockState());
				level.setBlockAndUpdate(lever, Blocks.LEVER.defaultBlockState());
				CopperGolem golem = Kit.golem(level, center);
				golem.setAttached(Owners.OWNER, player.getUUID());
				player.teleportTo(center.getX() + 0.5, center.getY(), center.getZ() + 2.5);
				ProgramScreen.open(player, golem);
				return new Object[] {golem, from, into, lever};
			});
			CopperGolem golem = (CopperGolem) setup[0];
			BlockPos from = (BlockPos) setup[1];
			BlockPos into = (BlockPos) setup[2];
			BlockPos lever = (BlockPos) setup[3];

			// Sort is chosen, and cannot be changed, saved over or deleted.
			press(session, "f:0:0", Map.of("text", "cobblestone"));
			press(session, "save", Map.of());
			press(session, "delete", Map.of());
			press(session, "delete", Map.of());
			check(Kit.ask(session, server -> Library.own(session.player()).isEmpty()), "Sort was saved as a program of the player's own");

			press(session, "new", Map.of());
			press(session, "add:take", Map.of());
			press(session, "f:0:1", Map.of("text", where(from)));
			press(session, "add:put", Map.of());
			press(session, "f:1:1", Map.of("text", where(into)));
			press(session, "add:when", Map.of());
			press(session, "f:0:0", Map.of("text", where(lever)));
			press(session, "add:wait", Map.of());
			press(session, "f:3:0", Map.of("text", "forever"));
			press(session, "run", Map.of());
			check(Kit.ask(session, server -> Programs.of(golem)) == null, "a program with a bad line was run");
			check(Kit.ask(session, server -> Library.own(session.player()).isEmpty()), "a program with a bad line was saved");
			session.waitTicks(10);
			shoot(context, "copper-golem-workers-program-blocks");

			press(session, "view:text", Map.of());
			press(session, "remove:3", Map.of());
			press(session, "name", Map.of("text", "Cobble mover"));
			press(session, "colour", Map.of());
			session.waitTicks(10);
			shoot(context, "copper-golem-workers-program-text");
			press(session, "run", Map.of());
			String expected = "when powered " + where(lever) + "\n"
				+ "take any from " + where(from) + "\n"
				+ "put any into " + where(into) + "\n";
			Library.Saved kept = Kit.ask(session, server -> Library.own(session.player()).isEmpty() ? null : Library.own(session.player()).getFirst());
			check(kept != null && kept.name().equals("Cobble mover") && kept.text().equals(expected),
				"the screen kept " + kept + ", not Cobble mover with\n" + expected);
			check(Kit.ask(session, server -> Programs.idOf(golem)).equals(kept.id()), "Run did not give the golem the program");
			DyeColor colour = Kit.ask(session, server -> Rods.colourOf(golem));
			check(colour != null && colour == kept.colour(), "the golem's rod wears " + colour + ", not the program's " + kept.colour());

			// Saved again, under a new name: the golem running it takes the change.
			press(session, "name", Map.of("text", "Cobble hauler"));
			press(session, "save", Map.of());
			check(Kit.ask(session, server -> Programs.of(golem).program().name()).equals("Cobble hauler"), "saving did not reach the golem running it");
			press(session, "colour", Map.of());
			press(session, "save", Map.of());
			DyeColor recoloured = Kit.ask(session, server -> Rods.colourOf(golem));
			check(recoloured != null && recoloured != colour && recoloured == Kit.ask(session, server -> Library.own(session.player()).getFirst().colour()),
				"recolouring the program left the golem's knob " + recoloured);

			// A copy of Sort is a program of the player's own, with Sort's text.
			press(session, "pick:" + Library.SORT_ID, Map.of());
			press(session, "copy", Map.of());
			press(session, "save", Map.of());
			check(Kit.ask(session, server -> Library.own(session.player()).size() == 2
				&& Library.own(session.player()).get(1).text().equals(Library.SORT.text())), "copying Sort did not keep a sorter of the player's own");
			press(session, "close", Map.of());
			Kit.command(session, "tp " + Kit.ask(session, server -> session.player().getName().getString()) + " " + (golem.getX() + 2.2) + " " + golem.getY() + " " + (golem.getZ() + 2.2) + " facing entity " + golem.getStringUUID() + " eyes");
			session.waitTicks(20);
			shoot(context, "copper-golem-workers-rod");

			session.waitTicks(200);
			check(Kit.ask(session, server -> Kit.count(Kit.containerAt(server.overworld(), into), Items.COBBLESTONE)) == 0,
				"the golem ran before its lever was pulled");
			Kit.ask(session, server -> {
				ServerLevel level = server.overworld();
				((LeverBlock) Blocks.LEVER).pull(level.getBlockState(lever), level, lever, null);
				return null;
			});
			int ran = Kit.waitFor(session, 1200, () -> Kit.ask(session, server ->
				Kit.count(Kit.containerAt(server.overworld(), into), Items.COBBLESTONE) == 64));
			check(ran > 0, "pulling the lever did not run the program. Last run stopped at " + Kit.ask(session, server -> Programs.lastFailure(golem)));
			session.waitTicks(300);
			check(Kit.ask(session, server -> Kit.count(Kit.containerAt(server.overworld(), into), Items.COBBLESTONE)) == 64,
				"one pulse ran the program more than once");

			// Deleted, asked twice: the golem running it sorts again, and its knob is copper again.
			Kit.ask(session, server -> {
				ProgramScreen.open(session.player(), golem);
				return null;
			});
			press(session, "pick:" + kept.id(), Map.of());
			press(session, "delete", Map.of());
			check(Kit.ask(session, server -> Programs.idOf(golem)).equals(kept.id()), "one press of Delete deleted it");
			press(session, "delete", Map.of());
			press(session, "close", Map.of());
			check(Kit.ask(session, server -> Programs.idOf(golem)).equals(Library.SORT_ID), "deleting its program did not set the golem sorting");
			check(Kit.ask(session, server -> Rods.colourOf(golem)) == null, "a sorting golem still wears its deleted program's colour");
			check(Kit.ask(session, server -> Library.own(session.player()).size()) == 1, "deleting did not leave just the copy of Sort");

			// Built from the palette alone: a repeat or an if takes the steps after it inside, and end closes it.
			Kit.ask(session, server -> {
				ProgramScreen.open(session.player(), golem);
				return null;
			});
			press(session, "new", Map.of());
			for (String verb : new String[] {"repeat", "take", "if", "sort", "end", "wait", "end", "sort"}) press(session, "add:" + verb, Map.of());
			press(session, "save", Map.of());
			press(session, "close", Map.of());
			String nested = Kit.ask(session, server -> Library.own(session.player()).getLast().text());
			String wanted = "repeat 2\n  take any from nearest chest\n  if holding any\n    sort\n  end\n  wait 20\nend\nsort\n";
			check(Program.parse(nested).program().print().equals(wanted), "steps added from the palette went\n" + nested + "not\n" + wanted);
			Kit.said("written on the screen; the lever set it off, once, " + ran + " ticks to the put");
		});
		Kit.passed("ScreenAndTrigger");
	}

	/** Sends what the client sends when a button is pressed or a box typed in. */
	private static void press(Smoke.Session session, String component, Map<String, String> data) {
		Kit.ask(session, server -> {
			ServerPlayer player = session.player();
			String screen = PandoricalApi.screensImpl().openScreenId(player.getUUID());
			check(screen != null, "the program screen is not open for " + component);
			PandoricalApi.screensImpl().handleAction(player, new ScreenActionC2S(screen, component, "click", data));
			return null;
		});
	}

	private static String where(BlockPos pos) {
		return pos.getX() + " " + pos.getY() + " " + pos.getZ();
	}

	private static void shoot(ClientGameTestContext context, String name) {
		context.takeScreenshot(TestScreenshotOptions.of(name).withSize(1280, 720).disableCounterPrefix());
	}
}
