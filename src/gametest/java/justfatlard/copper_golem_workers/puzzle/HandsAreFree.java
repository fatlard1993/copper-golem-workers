package justfatlard.copper_golem_workers.puzzle;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.Set;
import justfatlard.pandorical.gametest.Smoke;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.world.entity.animal.golem.CopperGolem;
import net.minecraft.world.item.Items;

import static justfatlard.copper_golem_workers.puzzle.Match.ask;
import static justfatlard.copper_golem_workers.puzzle.Match.check;

/** Nobody comes into a puzzle room carrying a fight's kit, and the golem's programs open with the level's own item in hand. */
public final class HandsAreFree implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		Smoke.run(context, "copper-golem-workers-justfatlard", session -> {
			Match.play(session, 1);
			String carried = ask(session, server -> session.player().getInventory().isEmpty() ? "" : session.player().getMainHandItem().toString());
			check(carried.isEmpty(), "they arrive carrying a kit, " + carried + " in hand");
		});
		Smoke.run(context, "copper-golem-workers-justfatlard", session -> {
			Room room = Match.play(session, 8);
			check(ask(session, server -> session.player().getMainHandItem().is(Items.EMERALD)), "the emerald is not in their hand, so this proves nothing");
			context.runOnClient(mc -> { if (mc.gui.screen() != null) mc.gui.screen().onClose(); });
			context.getInput().holdKey(options -> options.keyShift);
			ask(session, server -> {
				CopperGolem golem = room.golems().getFirst();
				session.player().teleportTo(room.level(), golem.getX(), golem.getY(), golem.getZ() + 1.5, Set.of(), 180F, 40F, true);
				return null;
			});
			session.waitTicks(5);
			context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_RIGHT);
			session.waitTicks(10);
			context.getInput().releaseKey(options -> options.keyShift);
			check(context.computeOnClient(mc -> mc.gui.screen() != null), "the golem's programs do not open with the level's emerald in hand");
		});
		System.out.println("[copper-golem-workers test] PASSED HandsAreFree");
	}
}
