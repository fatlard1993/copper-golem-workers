package justfatlard.copper_golem_workers.gametest;

import java.util.List;
import java.util.Map;

import justfatlard.copper_golem_workers.Library;
import justfatlard.copper_golem_workers.Owners;
import justfatlard.copper_golem_workers.ProgramScreen;
import justfatlard.copper_golem_workers.Programs;
import justfatlard.copper_golem_workers.Shelf;
import justfatlard.pandorical.api.PandoricalApi;
import justfatlard.pandorical.gametest.Smoke;
import justfatlard.pandorical.protocol.ScreenActionC2S;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.animal.golem.CopperGolem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import static justfatlard.copper_golem_workers.gametest.Kit.check;

/**
 * A program pasted in as one line, steps between {@code ;}, as one copied out of the game reads, comes in
 * as its lines. Saved and put on the server, it is on the shelf for anyone; picked from the shelf and run,
 * the golem does it; and the one who shared it takes it off again. Someone else's, no one but they or an
 * operator takes off or publishes over.
 */
public final class SharedPrograms implements FabricClientGameTest {

	@Override
	public void runTest(ClientGameTestContext context) {
		Smoke.run(context, Kit.MOD_ID, session -> {
			Kit.prepare(session);
			BlockPos[] at = Kit.ask(session, server -> {
				ServerLevel level = server.overworld();
				ServerPlayer player = session.player();
				BlockPos center = Kit.yard(level, player.blockPosition().offset(-40, 0, -40), 5, 3);
				BlockPos from = center.offset(-2, 0, -2);
				BlockPos into = center.offset(2, 0, -2);
				Kit.chest(level, from, new ItemStack(Items.COBBLESTONE, 64));
				Kit.chest(level, into);
				CopperGolem golem = Kit.golem(level, center);
				golem.setAttached(Owners.OWNER, player.getUUID());
				player.teleportTo(center.getX() + 0.5, center.getY(), center.getZ() + 2.5);
				ProgramScreen.open(player, golem);
				return new BlockPos[] {from, into, golem.blockPosition()};
			});

			press(session, "new", Map.of());
			press(session, "view:text", Map.of());
			press(session, "add:line", Map.of());
			press(session, "line:0", Map.of("text", "take cobblestone from " + where(at[0]) + "; put any into " + where(at[1]) + "; wait 1200"));
			press(session, "name", Map.of("text", "Mover"));
			press(session, "save", Map.of());
			Kit.ask(session, server -> {
				List<Library.Saved> own = Library.own(session.player());
				check(own.size() == 1 && own.getFirst().text().strip().lines().count() == 3, "the pasted line was not kept as three steps: " + own);
				return null;
			});

			press(session, "share", Map.of());
			press(session, "publish", Map.of());
			Kit.ask(session, server -> {
				List<Shelf.Shared> shelf = Shelf.all(server);
				check(shelf.size() == 1 && shelf.getFirst().name().equals("Mover") && shelf.getFirst().author().equals(session.player().getUUID()),
					"the program is not on the server's shelf: " + shelf);
				check(!shelf.getFirst().id().equals(Library.own(session.player()).getFirst().id()), "the shelf's copy shares an id with the author's own program");
				return null;
			});

			press(session, "shelf", Map.of());
			press(session, "run", Map.of());
			Kit.ask(session, server -> {
				CopperGolem golem = server.overworld().getEntitiesOfClass(CopperGolem.class, new net.minecraft.world.phys.AABB(at[2]).inflate(4)).getFirst();
				check(Shelf.all(server).getFirst().id().equals(Programs.idOf(golem)), "the golem does not run the shelf's program");
				return null;
			});
			int moved = Kit.waitFor(session, 1200, () -> Kit.ask(session, server ->
				Kit.count(Kit.containerAt(server.overworld(), at[1]), Items.COBBLESTONE) == 64));
			check(moved > 0, "the shelf's program did not move the stack");

			press(session, "delete", Map.of());
			press(session, "delete", Map.of());
			check(Kit.ask(session, server -> Shelf.all(server).isEmpty()), "the one who shared it could not take it off the server");
			check(Kit.ask(session, server -> Library.own(session.player()).size() == 1), "taking it off the server deleted the author's own program");

			// Someone else's, and the player no operator: Remove does nothing, and publishing over its id is refused.
			java.util.UUID theirs = java.util.UUID.randomUUID();
			Kit.ask(session, server -> {
				java.util.UUID source = java.util.UUID.randomUUID();
				server.overworld().setAttached(Shelf.SHELF, List.of(new Shelf.Shared(theirs, source, java.util.UUID.randomUUID(), "someone", "Theirs", null, "sort\n")));
				// Publishing from a program of the same id is a new entry of the player's, never theirs changed.
				check(Shelf.publish(session.player(), new Library.Saved(source, "Mine now", null, "wait 20\n")) == null, "publishing beside someone else's was refused");
				check(Shelf.find(server, theirs).name().equals("Theirs") && Shelf.all(server).size() == 2, "a program someone else shared was published over");
				Shelf.remove(server, Shelf.all(server).get(1).id());
				return null;
			});
			Kit.command(session, "deop " + Kit.ask(session, server -> session.player().getGameProfile().name()));
			// The world's host keeps an operator's say in a singleplayer world whatever the op list says: then
			// Remove is theirs to use, and only that it asks who is removing can be checked.
			boolean operator = Kit.ask(session, server -> Shelf.mayRemove(session.player(), Shelf.all(server).getFirst()));
			press(session, "shelf", Map.of());
			press(session, "shelf", Map.of());
			press(session, "pick:" + theirs, Map.of());
			press(session, "delete", Map.of());
			press(session, "delete", Map.of());
			Kit.ask(session, server -> {
				if (operator) {
					check(Shelf.all(server).isEmpty(), "an operator could not take off someone else's program");
					Kit.said("the host is an operator here: someone else's program came off for them, as it would for an operator");
				} else {
					check(Shelf.all(server).size() == 1 && Shelf.all(server).getFirst().name().equals("Theirs"), "a program someone else shared was taken off, or changed");
				}
				server.overworld().setAttached(Shelf.SHELF, List.of());
				return null;
			});
			press(session, "close", Map.of());

			// The same by command, for a player without the screen, looking at their golem.
			Kit.ask(session, server -> {
				ServerPlayer player = session.player();
				CopperGolem golem = server.overworld().getEntitiesOfClass(CopperGolem.class, new net.minecraft.world.phys.AABB(at[2]).inflate(4)).getFirst();
				player.teleportTo(golem.getX() + 0.5, golem.getY(), golem.getZ() - 2.5);
				player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, golem.getEyePosition());
				check(run(player, "golem share server Mover") == 1, "/golem share server did not share it");
				check(Shelf.all(server).size() == 1, "/golem share server put " + Shelf.all(server).size() + " on the shelf");
				check(run(player, "golem shelf") == 1, "/golem shelf did not list it");
				check(run(player, "golem shelf copy mover") == 1 && Library.own(player).size() == 2, "/golem shelf copy did not keep a copy");
				check(run(player, "golem shelf use Mover") == 1 && Shelf.all(server).getFirst().id().equals(Programs.idOf(golem)), "/golem shelf use did not give it to the golem");
				check(run(player, "golem shelf remove Mover") == 1 && Shelf.all(server).isEmpty(), "/golem shelf remove did not take it off");
				check(run(player, "golem shelf use Mover") == 0, "/golem shelf use found a program taken off");
				return null;
			});
			Kit.said("pasted as one line, shared on the server, run from it in " + moved + " ticks, and taken off again; the same by command");
		});
		Kit.passed("SharedPrograms");
	}

	private static void press(Smoke.Session session, String component, Map<String, String> data) {
		Kit.ask(session, server -> {
			ServerPlayer player = session.player();
			String screen = PandoricalApi.screensImpl().openScreenId(player.getUUID());
			check(screen != null, "the program screen is not open for " + component);
			PandoricalApi.screensImpl().handleAction(player, new ScreenActionC2S(screen, component, "click", data));
			return null;
		});
	}

	/** Runs a command as the player, as they would type it; what it returns. */
	private static int run(ServerPlayer player, String command) {
		int[] result = new int[1];
		player.level().getServer().getCommands().performPrefixedCommand(player.createCommandSourceStack().withCallback((ok, value) -> result[0] = value), command);
		return result[0];
	}

	private static String where(BlockPos pos) {
		return pos.getX() + " " + pos.getY() + " " + pos.getZ();
	}
}
