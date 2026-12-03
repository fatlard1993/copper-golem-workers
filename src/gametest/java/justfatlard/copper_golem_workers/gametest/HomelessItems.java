package justfatlard.copper_golem_workers.gametest;

import justfatlard.pandorical.gametest.Smoke;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import static justfatlard.copper_golem_workers.gametest.Kit.check;

/**
 * A copper chest whose first stack has nowhere to go (a music disc, among chests of building blocks
 * and no empty one) and whose second, oak planks, has no chest of its own. Vanilla's golem picks up
 * the disc and carries it forever. This one puts the disc back and moves on, and files the planks
 * with the spruce planks, their family, not with the cobblestone.
 */
public final class HomelessItems implements FabricClientGameTest {

	private static final int GIVE_UP = 3000;

	@Override
	public void runTest(ClientGameTestContext context) {
		Smoke.run(context, Kit.MOD_ID, session -> {
			Kit.prepare(session);
			BlockPos[] at = Kit.ask(session, server -> {
				ServerLevel level = server.overworld();
				BlockPos center = Kit.yard(level, session.player().blockPosition().offset(0, 0, 40), 6, 3);
				BlockPos spruce = center.offset(4, 0, -2);
				BlockPos cobble = center.offset(4, 0, 2);
				BlockPos source = center.offset(-4, 0, 0);
				Kit.chest(level, cobble, new ItemStack(Items.COBBLESTONE));
				Kit.chest(level, spruce, new ItemStack(Items.SPRUCE_PLANKS));
				Kit.copperChest(level, source, new ItemStack(Items.MUSIC_DISC_CAT), new ItemStack(Items.OAK_PLANKS, 32));
				Kit.golem(level, center);
				return new BlockPos[] {spruce, cobble, source};
			});

			int took = Kit.waitFor(session, GIVE_UP, () -> Kit.ask(session, server ->
				Kit.count(Kit.containerAt(server.overworld(), at[0]), Items.OAK_PLANKS) == 32));
			check(took > 0, "the oak planks never reached the spruce planks: jammed on the disc, or filed elsewhere");
			Kit.said("the planks were filed with their family in " + took + " ticks, past a homeless disc");
			Kit.ask(session, server -> {
				ServerLevel level = server.overworld();
				check(Kit.count(Kit.containerAt(level, at[1]), Items.OAK_PLANKS) == 0, "planks went in with the cobblestone");
				check(Kit.count(Kit.containerAt(level, at[2]), Items.MUSIC_DISC_CAT) == 1, "the homeless disc is not back in the copper chest");
				check(Kit.count(Kit.containerAt(level, at[0]), Items.MUSIC_DISC_CAT) == 0
					&& Kit.count(Kit.containerAt(level, at[1]), Items.MUSIC_DISC_CAT) == 0, "the disc was put somewhere it does not belong");
				return null;
			});
		});
		Kit.passed("HomelessItems");
	}
}
