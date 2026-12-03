package justfatlard.copper_golem_workers.gametest;

import java.util.UUID;

import justfatlard.copper_golem_workers.Library;
import justfatlard.copper_golem_workers.Owners;
import justfatlard.copper_golem_workers.ProgramScreen;
import justfatlard.copper_golem_workers.Programs;
import justfatlard.pandorical.api.PandoricalApi;
import justfatlard.pandorical.gametest.Smoke;
import justfatlard.pandorical.protocol.ScreenActionC2S;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.animal.golem.CopperGolem;

import static justfatlard.copper_golem_workers.gametest.Kit.check;

/**
 * The limit on a player's programs: at it, a new program is refused, by the library and by the
 * screen's New, while one already kept can still be saved; lowered below what a player keeps, their
 * programs stay and stay savable, and only new ones are refused. A program made without room (a
 * recording, a typed one) is still handed back for a golem to run. Sort is never kept, and never
 * deleted. Without the screen, programs are listed, given to a golem and deleted by name, so a player at
 * the limit can always make room. Nobody gives their program to another's golem. The library survives
 * death, and comes back the same from being saved.
 */
public final class LibraryLimit implements FabricClientGameTest {

	@Override
	public void runTest(ClientGameTestContext context) {
		Smoke.run(context, Kit.MOD_ID, session -> {
			Kit.prepare(session);
			Kit.ask(session, server -> {
				ServerPlayer player = session.player();
				Library.setMost(player, 2);
				check(Library.most(server) == 2, "the limit did not take");

				check(Library.put(player, saved("A")) && Library.put(player, saved("B")), "programs under the limit were refused");
				check(!Library.put(player, saved("C")), "a program past the limit was kept");
				check(Library.own(player).size() == 2, "the library holds " + Library.own(player).size() + ", not 2");

				boolean[] kept = new boolean[1];
				Library.Saved loose = Library.keep(player, "Recorded", "sort\n", kept);
				check(!kept[0] && loose != null && Library.own(player).size() == 2, "a program made at the limit was kept, or not handed back");

				Library.setMost(player, 1);
				Library.Saved a = Library.own(player).getFirst();
				check(Library.put(player, new Library.Saved(a.id(), "A, renamed", a.colour(), "wait 5\n")), "lowering the limit stopped a kept program being saved");
				check(Library.own(player).size() == 2 && Library.own(player).getFirst().name().equals("A, renamed"), "saving under a lowered limit lost a program");
				check(!Library.put(player, saved("D")), "a new program was kept past a lowered limit");

				check(!Library.put(player, Library.SORT), "Sort was kept as the player's own");
				Library.delete(player, Library.SORT_ID);
				check(Library.find(player, Library.SORT_ID) != null && Library.own(player).size() == 2, "deleting Sort did something");

				CopperGolem golem = Kit.golem(server.overworld(), player.blockPosition().offset(3, 0, 0));
				golem.setAttached(Owners.OWNER, player.getUUID());
				ProgramScreen.open(player, golem);
				return null;
			});
			press(session, "new");
			press(session, "save");
			check(Kit.ask(session, server -> Library.own(session.player()).size()) == 2, "the screen made a program past the limit");
			press(session, "close");

			// The way for players without the screen: list, use by name, delete by name.
			Kit.ask(session, server -> {
				ServerPlayer player = session.player();
				CopperGolem golem = server.overworld().getEntitiesOfClass(CopperGolem.class, player.getBoundingBox().inflate(6)).getFirst();
				player.teleportTo(golem.getX() + 3, golem.getY(), golem.getZ());
				player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, golem.getEyePosition());
				run(player, "golem programs");
				run(player, "golem program use b");
				check(Programs.of(golem) != null && Programs.of(golem).program().name().equals("B"), "use did not give the golem B, named any case");
				run(player, "golem program delete B");
				check(Library.own(player).size() == 1 && Programs.of(golem) == null, "delete did not delete B and set its golem sorting");
				run(player, "golem program delete Sort");
				check(Library.find(player, Library.SORT_ID) != null, "Sort was deleted by name");
				check(!Library.put(player, saved("E")), "a new program was kept past the lowered limit of 1");
				run(player, "golem program delete a, renamed");
				check(Library.put(player, saved("E")), "deleting by name made no room");

				// Another player's golem: its programs are not this player's to set.
				golem.setAttached(Owners.OWNER, UUID.randomUUID());
				run(player, "golem program use E");
				check(Programs.of(golem) == null, "a player gave their program to someone else's golem");
				return null;
			});

			// The library is the player's through death, and through being saved and loaded again.
			Kit.ask(session, server -> {
				ServerPlayer player = session.player();
				java.util.List<Library.Saved> before = Library.own(player);
				var saved = Library.Saved.CODEC.listOf().encodeStart(net.minecraft.nbt.NbtOps.INSTANCE, before).getOrThrow();
				check(Library.Saved.CODEC.listOf().parse(net.minecraft.nbt.NbtOps.INSTANCE, saved).getOrThrow().equals(before),
					"the library does not come back the same from being saved");
				player.kill(server.overworld());
				ServerPlayer reborn = server.getPlayerList().respawn(player, false, net.minecraft.world.entity.Entity.RemovalReason.KILLED);
				check(Library.own(reborn).equals(before), "the library was lost when the player died: " + Library.own(reborn));
				return null;
			});
			Kit.ask(session, server -> {
				Library.setMost(session.player(), Library.MOST_FALLBACK);
				return null;
			});
			Kit.said("the limit refused new programs and kept the old ones savable");
		});
		Kit.passed("LibraryLimit");
	}

	private static void run(ServerPlayer player, String command) {
		player.level().getServer().getCommands().performPrefixedCommand(player.createCommandSourceStack(), command);
	}

	private static Library.Saved saved(String name) {
		return new Library.Saved(UUID.randomUUID(), name, null, "sort\n");
	}

	private static void press(Smoke.Session session, String component) {
		Kit.ask(session, server -> {
			ServerPlayer player = session.player();
			String screen = PandoricalApi.screensImpl().openScreenId(player.getUUID());
			check(screen != null, "the program screen is not open for " + component);
			PandoricalApi.screensImpl().handleAction(player, new ScreenActionC2S(screen, component, "click", java.util.Map.of()));
			return null;
		});
	}
}
