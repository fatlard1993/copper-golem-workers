package justfatlard.copper_golem_workers.gametest;

import justfatlard.copper_golem_workers.Owners;
import justfatlard.copper_golem_workers.Programs;
import justfatlard.copper_golem_workers.program.Program;
import justfatlard.pandorical.gametest.Smoke;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.animal.golem.CopperGolem;
import net.minecraft.world.entity.animal.sheep.Sheep;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import static justfatlard.copper_golem_workers.gametest.Kit.check;

/**
 * A tool is what it holds: shears taken from a chest and used on the nearest sheep, put back worn by the
 * shearing, and the wool picked up off the ground with the hand free again and put away.
 */
public final class Shearing implements FabricClientGameTest {

	@Override
	public void runTest(ClientGameTestContext context) {
		Smoke.run(context, Kit.MOD_ID, session -> {
			Kit.prepare(session);
			Object[] setup = Kit.ask(session, server -> {
				ServerLevel level = server.overworld();
				BlockPos center = Kit.yard(level, session.player().blockPosition().offset(-40, 0, 0), 6, 4);
				BlockPos tools = center.offset(-3, 0, -3);
				BlockPos wool = center.offset(-1, 0, -3);
				BlockPos pen = center.offset(4, 0, 2);
				Kit.chest(level, tools, new ItemStack(Items.SHEARS));
				Kit.chest(level, wool);
				Sheep sheep = EntityTypes.SHEEP.create(level, EntitySpawnReason.COMMAND);
				sheep.snapTo(pen.getX() + 0.5, pen.getY(), pen.getZ() + 0.5, 0F, 0F);
				// Kept where it is by having no speed, not by having no AI: a mob without AI is never pushed, and stood
				// between the golem and its wool it would be a wall no real sheep is.
				sheep.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED).setBaseValue(0);
				level.addFreshEntity(sheep);
				CopperGolem golem = Kit.golem(level, center);
				golem.setAttached(Owners.OWNER, session.player().getUUID());
				Program.Parsed parsed = Program.parse(String.join("\n",
					"take shears from " + where(tools),
					"use on nearest sheep",
					"put shears into " + where(tools),
					"pick up #wool near " + where(pen),
					"put any into " + where(wool),
					"wait 1200"));
				check(parsed.ok(), "the test program does not parse: " + parsed.problems());
				Programs.assign(golem, parsed.program());
				return new Object[] {golem, sheep, tools, wool};
			});
			CopperGolem golem = (CopperGolem) setup[0];
			Sheep sheep = (Sheep) setup[1];
			BlockPos tools = (BlockPos) setup[2];
			BlockPos wool = (BlockPos) setup[3];

			// The first reason a pass stopped, kept: the passes after it fail on the sheep being sheared already.
			java.util.concurrent.atomic.AtomicReference<String> first = new java.util.concurrent.atomic.AtomicReference<>();
			int done = Kit.waitFor(session, 2400, () -> Kit.ask(session, server -> {
				String failure = Programs.lastFailure(golem);
				if (failure != null) first.compareAndSet(null, failure);
				return Kit.count(Kit.containerAt(server.overworld(), wool), Items.WOOL.pick(sheep.getColor())) > 0;
			}));
			check(done > 0, "no wool reached the chest: " + Kit.ask(session, server -> "the first pass stopped at " + first.get() + ", the last at " + Programs.lastFailure(golem)
				+ "; sheared " + sheep.isSheared() + ", hand " + golem.getMainHandItem()
				+ ", on the ground " + server.overworld().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, golem.getBoundingBox().inflate(12)).stream()
					.map(item -> item.getItem() + " at " + item.blockPosition().toShortString()).toList()
				+ ", tools chest " + Kit.containerAt(server.overworld(), tools).getItem(0) + ", golem at " + golem.blockPosition().toShortString()));
			Kit.ask(session, server -> {
				check(sheep.isSheared(), "the sheep was not sheared");
				net.minecraft.world.Container chest = Kit.containerAt(server.overworld(), tools);
				ItemStack shears = chest.getItem(0);
				check(shears.is(Items.SHEARS) && shears.getDamageValue() == 1, "the chest holds " + shears + ", not the shears back worn once");
				check(golem.getMainHandItem().isEmpty(), "the golem still carries " + golem.getMainHandItem());
				return null;
			});
			Kit.said("took shears, sheared a sheep, put them back and its wool away in " + done + " ticks");
		});
		Kit.passed("Shearing");
	}

	private static String where(BlockPos pos) {
		return pos.getX() + " " + pos.getY() + " " + pos.getZ();
	}
}
