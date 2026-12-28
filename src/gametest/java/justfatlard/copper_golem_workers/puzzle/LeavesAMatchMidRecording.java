package justfatlard.copper_golem_workers.puzzle;

import justfatlard.copper_golem_workers.Possession;
import justfatlard.pandorical.gametest.Smoke;
import justfatlard.pvp_dimensions.api.GameRun;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import static justfatlard.copper_golem_workers.puzzle.Match.ask;
import static justfatlard.copper_golem_workers.puzzle.Match.check;

/** A match left in the middle of a recording gives back everything the player came with, at home. */
public final class LeavesAMatchMidRecording implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		Smoke.run(context, "copper-golem-workers-justfatlard", session -> {
			ask(session, server -> {
				session.player().getInventory().clearContent();
				session.player().getInventory().setItem(4, new ItemStack(Items.DIAMOND, 5));
				session.player().getInventory().setItem(20, new ItemStack(Items.NETHERITE_SWORD));
				return null;
			});
			Room room = Match.play(session, 1);
			Match.record(session);
			ask(session, server -> {
				Match.use(session.player(), room.at(3, 0, 2));
				server.getCommands().performPrefixedCommand(session.player().createCommandSourceStack(), "pvp leave");
				return null;
			});
			session.waitTicks(60);
			ask(session, server -> {
				ServerPlayer player = session.player();
				check(!Possession.isPossessing(player), "still recording after leaving the match");
				check(GameRun.of(player) == null && player.level() == server.overworld(), "not home after leaving, but in " + player.level().dimension().identifier());
				check(player.getInventory().getItem(4).is(Items.DIAMOND) && player.getInventory().getItem(4).getCount() == 5
					&& player.getInventory().getItem(20).is(Items.NETHERITE_SWORD), "what the player came with is gone: they carry " + player.getInventory().getNonEquipmentItems().stream().filter(stack -> !stack.isEmpty()).toList());
				check(!player.getInventory().contains(stack -> stack.is(Items.COPPER_INGOT)), "the golem's ingots came home with the player");
				return null;
			});
		});
		System.out.println("[copper-golem-workers test] PASSED LeavesAMatchMidRecording");
	}
}
