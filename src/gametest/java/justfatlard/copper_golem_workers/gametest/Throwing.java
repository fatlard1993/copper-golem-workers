package justfatlard.copper_golem_workers.gametest;

import java.util.List;

import justfatlard.copper_golem_workers.Owners;
import justfatlard.copper_golem_workers.Possession;
import justfatlard.copper_golem_workers.Programs;
import justfatlard.copper_golem_workers.program.Program;
import justfatlard.pandorical.gametest.Smoke;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.animal.golem.CopperGolem;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;

import static justfatlard.copper_golem_workers.gametest.Kit.check;

/**
 * Throwing: a program's {@code throw toward} lands the golem's whole stack where it says, and the drop
 * key, pressed while a player is the golem, is recorded as that step and thrown the golem's way.
 */
public final class Throwing implements FabricClientGameTest {

	@Override
	public void runTest(ClientGameTestContext context) {
		Smoke.run(context, Kit.MOD_ID, session -> {
			Kit.prepare(session);

			BlockPos spot = Kit.ask(session, server -> {
				ServerLevel level = server.overworld();
				BlockPos center = Kit.yard(level, session.player().blockPosition().offset(0, 0, 40), 6, 4);
				BlockPos chest = center.offset(-3, 0, -3);
				BlockPos target = center.offset(3, 0, 2);
				Kit.chest(level, chest, new ItemStack(Items.BRICK, 30));
				CopperGolem golem = Kit.golem(level, center);
				golem.setAttached(Owners.OWNER, session.player().getUUID());
				Program.Parsed parsed = Program.parse(String.join("\n",
					"take brick from " + chest.getX() + " " + chest.getY() + " " + chest.getZ(),
					"throw toward " + target.getX() + " " + target.getY() + " " + target.getZ(),
					"wait 1200"));
				check(parsed.ok(), "the test program does not parse: " + parsed.problems());
				Programs.assign(golem, parsed.program());
				return target;
			});
			int landed = Kit.waitFor(session, 1200, () -> Kit.ask(session, server ->
				bricksNear(server.overworld(), spot, Items.BRICK) == 30));
			check(landed > 0, "the thrown stack did not land whole beside where it was thrown toward");
			Kit.said("a program threw a whole stack onto its mark in " + landed + " ticks");

			// Becoming a golem holding a stack and pressing the drop key while looking at the floor ahead.
			CopperGolem shown = Kit.ask(session, server -> {
				ServerLevel level = server.overworld();
				ServerPlayer player = session.player();
				BlockPos center = Kit.yard(level, player.blockPosition().offset(0, 0, -40), 6, 4);
				CopperGolem golem = Kit.golem(level, center);
				golem.setAttached(Owners.OWNER, player.getUUID());
				golem.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.FLINT, 12));
				player.teleportTo(center.getX() + 0.5, center.getY(), center.getZ() + 2.5);
				check(Possession.start(player, golem), "the player could not become the golem");
				player.snapTo(player.getX(), player.getY(), player.getZ(), 0F, 50F);
				check(player.getMainHandItem().is(Items.FLINT), "the player does not hold the golem's stack");
				player.drop(false);
				check(player.getMainHandItem().isEmpty(), "the drop key left part of the stack in hand");
				// Looked for at once: standing beside where it lands, the player picks it up again once it may.
				List<ItemEntity> thrown = level.getEntitiesOfClass(ItemEntity.class, golem.getBoundingBox().inflate(8),
					item -> item.getItem().is(Items.FLINT));
				check(thrown.size() == 1 && thrown.getFirst().getItem().getCount() == 12, "the whole stack was not thrown: " + thrown);
				return golem;
			});
			Kit.ask(session, server -> {
				session.player().setShiftKeyDown(true);
				return null;
			});
			session.waitTicks(40);
			Kit.ask(session, server -> {
				ServerPlayer player = session.player();
				player.setShiftKeyDown(false);
				check(!Possession.isPossessing(player), "holding sneak did not end it");
				String text = Programs.of(shown) == null ? "" : Programs.of(shown).text();
				check(text.startsWith("throw toward ") && text.strip().lines().count() == 1, "the drop key was recorded as\n" + text);
				return null;
			});
			Kit.said("the drop key, as the golem, recorded a throw");
		});
		Kit.passed("Throwing");
	}

	private static int bricksNear(ServerLevel level, BlockPos spot, Item item) {
		int count = 0;
		for (ItemEntity entity : level.getEntitiesOfClass(ItemEntity.class, new AABB(spot).inflate(1.5, 2, 1.5),
			entity -> entity.getItem().is(item) && entity.onGround())) count += entity.getItem().getCount();
		return count;
	}
}
