package justfatlard.copper_golem_workers.puzzle;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import justfatlard.copper_golem_workers.Owners;
import justfatlard.copper_golem_workers.Programs;
import justfatlard.pandorical.api.PandoricalApi;
import justfatlard.pandorical.gametest.Smoke;
import justfatlard.pandorical.program.Program;
import justfatlard.pvp_dimensions.arena.Arenas;
import justfatlard.pvp_dimensions.arena.Games;
import justfatlard.pvp_dimensions.arena.Travel;
import justfatlard.pvp_dimensions.api.GameRun;
import justfatlard.pvp_dimensions.preset.Preset;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.animal.golem.CopperGolem;

import static justfatlard.copper_golem_workers.puzzle.Match.ask;
import static justfatlard.copper_golem_workers.puzzle.Match.check;

/** Two players in one room: the first to click the golem has it and its programs at once, and once they leave it is the other's to take on. */
public final class SharedRoom implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		Smoke.run(context, "copper-golem-workers-justfatlard", session -> {
			AtomicReference<ServerPlayer> friend = new AtomicReference<>();
			ask(session, server -> {
				Preset preset = Games.kind(Games.game(GolemPuzzles.ID));
				preset.waitingRoom = false;
				preset.lateJoin = Preset.LateJoin.ALLOW;
				return Arenas.start(server, session.player(), "shared_room", preset, new Arenas.Start(Arenas.Invite.NOBODY, List.of(), false, true), why -> {
					throw new AssertionError("the match would not start: " + why);
				});
			});
			check(Match.waitFor(session, 2400, () -> GameRun.of(session.player()) != null && !Match.room(session.player()).golems().isEmpty()) >= 0, "no shared match began");
			ask(session, server -> {
				friend.set(Match.somebodyElse(server, "Friend"));
				Arenas.invite(server, Arenas.of(session.player()), friend.get().getUUID(), session.player());
				Travel.join(friend.get(), Arenas.of(session.player()));
				return null;
			});
			check(Match.waitFor(session, 1200, () -> GameRun.of(friend.get()) != null) >= 0, "nobody could join them");
			Room room = ask(session, server -> Match.room(friend.get()));
			CopperGolem golem = ask(session, server -> room.golems().getFirst());
			check(!ask(session, server -> GameRun.of(session.player()).alone()), "the match is one player's alone");
			check(owner(session, golem) == null, "the golem of a shared room is somebody's before anybody clicks it");

			UUID me = ask(session, server -> session.player().getUUID());
			sneakClick(session, session::player, golem);
			check(me.equals(owner(session, golem)), "the first to click the golem did not get it");
			check(ask(session, server -> PandoricalApi.screensImpl().openScreenId(session.player().getUUID())) != null, "the first click on a shared golem did not open its programs");
			sneakClick(session, friend::get, golem);
			check(me.equals(owner(session, golem)), "a friend's click took the golem from who had it");

			ask(session, server -> {
				session.player().closeContainer();
				server.getCommands().performPrefixedCommand(session.player().createCommandSourceStack(), "pvp leave");
				return null;
			});
			check(Match.waitFor(session, 600, () -> GameRun.of(session.player()) == null) >= 0, "they could not leave");
			sneakClick(session, friend::get, golem);
			check(friend.get().getUUID().equals(owner(session, golem)), "whoever stays cannot take on the golem of who left");
			ask(session, server -> {
				Programs.assign(golem, Program.parse(Puzzles.ALL.getFirst().answers().getFirst()).program());
				return null;
			});
			check(Match.waitFor(session, 2400, () -> justfatlard.pvp_dimensions.arena.Levels.solved(friend.get(), GolemPuzzles.ID) >= 1) >= 0, "the room could not be solved by whoever stayed");
		});
		System.out.println("[copper-golem-workers test] PASSED SharedRoom");
	}

	private static UUID owner(Smoke.Session session, CopperGolem golem) {
		return ask(session, server -> Owners.of(golem));
	}

	private static void sneakClick(Smoke.Session session, java.util.function.Supplier<ServerPlayer> who, CopperGolem golem) {
		ask(session, server -> {
			ServerPlayer player = who.get();
			player.teleportTo(golem.level() instanceof net.minecraft.server.level.ServerLevel level ? level : player.level(), golem.getX(), golem.getY(), golem.getZ() + 2, java.util.Set.of(), 180F, 0F, true);
			player.setShiftKeyDown(true);
			UseEntityCallback.EVENT.invoker().interact(player, player.level(), InteractionHand.MAIN_HAND, golem, null);
			player.setShiftKeyDown(false);
			return null;
		});
	}
}
