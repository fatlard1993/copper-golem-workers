package justfatlard.copper_golem_workers.puzzle;

import justfatlard.copper_golem_workers.Possession;
import justfatlard.copper_golem_workers.Programs;
import justfatlard.pandorical.gametest.Smoke;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.world.entity.animal.golem.CopperGolem;
import net.minecraft.world.item.Items;

import static justfatlard.copper_golem_workers.puzzle.Match.ask;
import static justfatlard.copper_golem_workers.puzzle.Match.check;

/**
 * Doing a level's whole job while recording does not solve it: the room goes back to how it began as
 * the recording ends, and the level is solved once the golem has done it.
 */
public final class ShowingIsNotSolving implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		Smoke.run(context, "copper-golem-workers-justfatlard", session -> {
			Room room = Match.play(session, 1);
			CopperGolem golem = Match.record(session);
			ask(session, server -> {
				Match.use(session.player(), room.at(3, 0, 2));
				Match.use(session.player(), room.at(9, 0, 2));
				check(room.count(9, 2, Items.COPPER_INGOT) == 16, "showing it did not move the ingots, so this proves nothing");
				return null;
			});
			session.waitTicks(80);
			check(Match.solved(session) == 0, "the level was solved by the player showing it");
			ask(session, server -> {
				Possession.endFor(session.player());
				check(room.count(3, 2, Items.COPPER_INGOT) == 16, "the ingots did not go back to the barrel");
				check(room.count(9, 2, Items.COPPER_INGOT) == 0, "the ingots stayed in the chest");
				check(room.golems().equals(java.util.List.of(golem)), "the golem shown was not kept: " + room.golems());
				check(golem.blockPosition().equals(room.at(6, 0, 4)), "the golem was not put back where the level starts it");
				check(Programs.of(golem) != null && Programs.of(golem).text().startsWith("take copper_ingot"), "the golem lost what was recorded");
				return null;
			});
			check(Match.waitFor(session, 1200, () -> justfatlard.pvp_dimensions.arena.Levels.solved(session.player(), GolemPuzzles.ID) == 1) >= 0,
				"the golem doing what it was shown did not solve the level: " + ask(session, server -> Programs.lastFailure(golem)));
		});
		System.out.println("[copper-golem-workers test] PASSED ShowingIsNotSolving");
	}
}
