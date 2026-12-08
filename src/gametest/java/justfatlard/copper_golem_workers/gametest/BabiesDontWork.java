package justfatlard.copper_golem_workers.gametest;

import justfatlard.copper_golem_workers.Owners;
import justfatlard.pandorical.api.PandoricalApi;
import justfatlard.pandorical.gametest.Smoke;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.animal.golem.CopperGolem;
import net.minecraft.world.item.ItemStack;

import static justfatlard.copper_golem_workers.gametest.Kit.check;

/**
 * A baby copper golem, as baby-golems tags it, is nobody's worker: sneak-using it with an empty hand
 * neither claims it nor, if it is already the player's, opens its programs. Grown, its tag gone, it
 * is claimed like any other.
 */
public final class BabiesDontWork implements FabricClientGameTest {

	/** baby-golems' {@code Babies.TAG}: this mod does not compile against that one. */
	private static final String BABY_TAG = "baby-golems.baby";

	@Override
	public void runTest(ClientGameTestContext context) {
		Smoke.run(context, Kit.MOD_ID, session -> {
			Kit.prepare(session);
			Kit.ask(session, server -> {
				ServerLevel level = server.overworld();
				ServerPlayer player = session.player();
				BlockPos center = Kit.yard(level, player.blockPosition().offset(40, 0, 40), 5, 3);
				CopperGolem stray = Kit.golem(level, center.offset(-2, 0, 0));
				stray.addTag(BABY_TAG);
				CopperGolem own = Kit.golem(level, center.offset(2, 0, 0));
				own.addTag(BABY_TAG);
				own.setAttached(Owners.OWNER, player.getUUID());
				player.teleportTo(center.getX() + 0.5, center.getY(), center.getZ() + 2.5);
				player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);

				check(!Owners.isWorker(stray), "a baby is a worker");
				sneakUse(player, level, stray);
				check(Owners.of(stray) == null, "sneak-using a baby claimed it");
				sneakUse(player, level, own);
				check(PandoricalApi.screensImpl().openScreenId(player.getUUID()) == null, "sneak-using its own baby opened its programs");

				stray.removeTag(BABY_TAG);
				check(Owners.isWorker(stray), "a grown golem is not a worker");
				sneakUse(player, level, stray);
				check(player.getUUID().equals(Owners.of(stray)), "sneak-using a grown golem did not claim it");
				return null;
			});
		});
		Kit.passed("BabiesDontWork");
	}

	private static void sneakUse(ServerPlayer player, ServerLevel level, CopperGolem golem) {
		player.setShiftKeyDown(true);
		UseEntityCallback.EVENT.invoker().interact(player, level, InteractionHand.MAIN_HAND, golem, null);
		player.setShiftKeyDown(false);
	}
}
