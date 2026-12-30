package justfatlard.copper_golem_workers.gametest;

import static justfatlard.copper_golem_workers.gametest.Kit.check;

import java.util.Arrays;
import justfatlard.chest_utils.block.ChestLocks;
import justfatlard.copper_golem_workers.Owners;
import justfatlard.pandorical.gametest.Smoke;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.animal.golem.CopperGolem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Two yards alike: bread to sort, ice in a chest, and an ice box the player has locked, with a second box
 * joined to it where Chest Utils locks a cabinet as one. The player's own golem ices them and puts the
 * bread in; a golem nobody owns does neither, and files the bread in a chest. The other yard's boxes are
 * open to the player's golem too, but walled off: it fetches no ice for them, and still finds its own.
 */
public final class LockedIceBoxes implements FabricClientGameTest {
	private static final int GIVE_UP = 6000;

	private record Yard(BlockPos[] boxes, BlockPos ice, BlockPos bread, CopperGolem golem) {}

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!Smoke.full()) return;
		if (!FabricLoader.getInstance().isModLoaded("lets-cook-justfatlard")) {
			Kit.said("SKIPPED LockedIceBoxes: Lets Cook is not here");
			return;
		}
		boolean cabinets = Arrays.stream(ChestLocks.class.getMethods()).anyMatch(method -> method.getName().equals("joined"));
		Smoke.run(context, Kit.MOD_ID, session -> {
			Kit.prepare(session);
			Yard[] yards = Kit.ask(session, server -> {
				ServerLevel level = server.overworld();
				Yard[] out = new Yard[2];
				for (int i = 0; i < 2; i++) {
					BlockPos center = Kit.yard(level, session.player().blockPosition().offset(0, 0, -40 - 20 * i), 6, 3);
					BlockPos first = center.offset(4, 0, -2);
					BlockPos[] boxes = cabinets ? new BlockPos[] {first, first.east()} : new BlockPos[] {first};
					for (BlockPos box : boxes) level.setBlockAndUpdate(box, BuiltInRegistries.BLOCK.getValue(Identifier.parse("lets-cook-justfatlard:ice_box")).defaultBlockState());
					ChestLocks.get(level).lock(session.player(), level.getBlockState(first), first);
					Kit.chest(level, center.offset(4, 0, 2), new ItemStack(Items.ICE, 64));
					Kit.chest(level, center.offset(0, 0, 2), new ItemStack(Items.BREAD));
					Kit.copperChest(level, center.offset(-4, 0, 0), new ItemStack(Items.BREAD, 12));
					CopperGolem golem = Kit.golem(level, center);
					if (i == 0) golem.setAttached(Owners.OWNER, session.player().getUUID());
					out[i] = new Yard(boxes, center.offset(4, 0, 2), center.offset(0, 0, 2), golem);
				}
				return out;
			});

			int[] most = {0};
			int owned = Kit.waitFor(session, GIVE_UP, () -> Kit.ask(session, server -> {
				most[0] = Math.max(most[0], yards[0].golem.getMainHandItem().is(Items.ICE) ? yards[0].golem.getMainHandItem().getCount() : 0);
				return in(server, Items.BREAD, yards[0].boxes) == 12 && in(server, Items.ICE, yards[0].ice) == 64 - 16 * yards[0].boxes.length;
			}));
			check(most[0] <= 16 * yards[0].boxes.length, "the owner's golem took " + most[0] + " ice, some for boxes it cannot get to");
			check(owned > 0, "the owner's golem did not keep its owner's locked ice box: " + Kit.ask(session, server ->
				in(server, Items.BREAD, yards[0].boxes) + " bread in it, " + in(server, Items.ICE, yards[0].ice) + " ice still in the chest"));
			int nobodys = Kit.waitFor(session, GIVE_UP, () -> Kit.ask(session, server -> in(server, Items.BREAD, yards[1].bread) == 13));
			check(nobodys > 0, "the unowned golem did not file the bread in the chest: " + Kit.ask(session, server -> in(server, Items.BREAD, yards[1].boxes) + " went in the locked ice box"));
			session.waitTicks(200);
			check(Kit.ask(session, server -> in(server, Items.ICE, yards[1].ice)) == 64, "the unowned golem fetched ice for a locked ice box");
			check(Kit.ask(session, server -> in(server, Items.ICE, yards[1].boxes) + in(server, Items.BREAD, yards[1].boxes)) == 0, "the unowned golem put something in a locked ice box");
			Kit.said("the owner's golem kept " + yards[0].boxes.length + " locked ice box(es) in " + owned + " ticks; the unowned one kept out");
		});
		Kit.passed("LockedIceBoxes");
	}

	private static int in(MinecraftServer server, Item item, BlockPos... containers) {
		return Arrays.stream(containers).mapToInt(at -> Kit.count(Kit.containerAt(server.overworld(), at), item)).sum();
	}
}
