package justfatlard.copper_golem_workers.gametest;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

import justfatlard.copper_golem_workers.Owners;
import justfatlard.copper_golem_workers.Programs;
import justfatlard.copper_golem_workers.Statues;
import justfatlard.pandorical.gametest.Smoke;
import justfatlard.pandorical.program.Program;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.golem.CopperGolem;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.zombie.Husk;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import static justfatlard.copper_golem_workers.gametest.Kit.check;

/**
 * The README's two fighters. The defender, sword in hand, kills a husk that comes near and walks back to
 * where it was given its program. The combat robot is turned to a statue, two of them, and the two statues
 * stack; one placed wakes its placer's, sword in hand and homed where it stands, and kills the husk beside
 * it. A program's {@code statue} step turns a golem to a statue too. Husks, as they do not burn by day, held
 * where they stand so a fight is where the test put it.
 */
public final class Combat implements FabricClientGameTest {

	@Override
	public void runTest(ClientGameTestContext context) {
		Smoke.run(context, Kit.MOD_ID, session -> {
			Kit.prepare(session);
			Kit.command(session, "difficulty easy");
			Kit.command(session, "gamemode creative");
			String defender = example("defender");
			String robot = example("combat-robot");
			Object[] setup = Kit.ask(session, server -> {
				ServerLevel level = server.overworld();
				BlockPos center = Kit.yard(level, session.player().blockPosition().offset(0, 0, -40), 14, 6);
				CopperGolem guard = armed(level, center.offset(-8, 0, 0), session);
				assign(guard, defender);
				Husk husk = husk(level, center.offset(-3, 0, 0));
				CopperGolem freezer = Kit.golem(level, center.offset(10, 0, 4));
				freezer.setAttached(Owners.OWNER, session.player().getUUID());
				assign(freezer, "statue");
				session.player().teleportTo(center.getX() + 0.5, center.getY(), center.getZ() - 5.5);
				return new Object[] {center, guard, husk, freezer};
			});
			BlockPos center = (BlockPos) setup[0];
			CopperGolem guard = (CopperGolem) setup[1];
			Husk husk = (Husk) setup[2];
			CopperGolem freezer = (CopperGolem) setup[3];
			BlockPos post = center.offset(-8, 0, 0);

			int killed = Kit.waitFor(session, 900, () -> !husk.isAlive());
			check(killed > 0, "the defender did not kill the husk: " + state(session, guard, husk));
			int back = Kit.waitFor(session, 600, () -> guard.blockPosition().equals(post));
			check(back > 0, "the defender did not walk back to its post: " + state(session, guard, husk));
			check(Kit.ask(session, server -> guard.getMainHandItem().getDamageValue() > 0), "the sword took no wear from the fight");
			Kit.said("the defender killed the husk in " + killed + " ticks and was back at its post " + back + " ticks later");

			// Two robots the same, sword and all: two statues, and the two stack.
			ItemStack statue = Kit.ask(session, server -> {
				ServerLevel level = server.overworld();
				BlockPos[] at = {center.offset(4, 0, -4), center.offset(6, 0, -4)};
				// One program of the player's, as two golems running it from a library have.
				justfatlard.copper_golem_workers.Library.Saved saved = new justfatlard.copper_golem_workers.Library.Saved(
					java.util.UUID.randomUUID(), "Combat Robot", net.minecraft.world.item.DyeColor.RED, Program.parse(robot).program().print());
				for (BlockPos pos : at) {
					CopperGolem one = armed(level, pos, session);
					Programs.assign(one, saved, pos);
					check(Statues.become(level, one), "a robot would not become a statue");
					check(!one.isAlive(), "the golem is still there beside its statue");
					check(level.getBlockState(pos).is(net.minecraft.tags.BlockTags.COPPER_GOLEM_STATUES), "no statue where the robot stood");
				}
				for (BlockPos pos : at) level.destroyBlock(pos, true, session.player());
				List<ItemEntity> dropped = level.getEntitiesOfClass(ItemEntity.class, new AABB(at[0]).minmax(new AABB(at[1])).inflate(2));
				int count = dropped.stream().mapToInt(item -> item.getItem().getCount()).sum();
				check(count == 2, "two statues broken dropped " + count);
				ItemStack first = dropped.getFirst().getItem();
				check(dropped.stream().allMatch(item -> ItemStack.isSameItemSameComponents(item.getItem(), first)), "the two statues do not stack: "
					+ dropped.stream().map(item -> item.getItem().getComponentsPatch().toString()).toList());
				check(first.get(DataComponents.CUSTOM_DATA) != null, "the statue dropped without its program");
				check(first.get(DataComponents.LORE) != null, "the statue does not say what it runs");
				ItemStack one = first.copyWithCount(1);
				dropped.forEach(ItemEntity::discard);
				return one;
			});
			Kit.said("two robots became statues, and the statues stack");

			Object[] woke = Kit.ask(session, server -> {
				ServerLevel level = server.overworld();
				BlockPos ground = center.offset(2, -1, 3);
				session.player().setItemInHand(InteractionHand.MAIN_HAND, statue);
				statue.useOn(new UseOnContext(session.player(), InteractionHand.MAIN_HAND,
					new BlockHitResult(Vec3.atCenterOf(ground).add(0, 0.5, 0), Direction.UP, ground, false)));
				BlockPos placed = ground.above();
				BlockState there = level.getBlockState(placed);
				check(!there.is(net.minecraft.tags.BlockTags.COPPER_GOLEM_STATUES), "the placed statue stayed a statue");
				List<CopperGolem> golems = level.getEntitiesOfClass(CopperGolem.class, new AABB(placed).inflate(1));
				check(golems.size() == 1, "placing the statue woke " + golems.size() + " golems");
				CopperGolem awake = golems.getFirst();
				check(session.player().getUUID().equals(Owners.of(awake)), "the woken golem is not its placer's");
				check(Programs.of(awake) != null && Programs.of(awake).program().text().equals(Program.parse(robot).program().print()),
					"the woken golem does not run the robot's program: " + Programs.of(awake));
				check(Programs.of(awake).home().equals(placed), "the woken golem's home is " + Programs.of(awake).home() + ", not where it was placed");
				check(awake.getMainHandItem().is(Items.DIAMOND_SWORD), "the woken golem lost its sword: " + awake.getMainHandItem());
				return new Object[] {awake, husk(level, placed.offset(4, 0, 0))};
			});
			CopperGolem awake = (CopperGolem) woke[0];
			Husk second = (Husk) woke[1];
			int fought = Kit.waitFor(session, 900, () -> !second.isAlive());
			check(fought > 0, "the woken robot did not kill the husk: " + state(session, awake, second));
			Kit.said("a placed statue woke as its placer's robot, sword in hand, and killed the husk in " + fought + " ticks");

			// By where it was last: turned to a statue in the middle of a tick, a golem on the move still finishes
			// that tick's step, and may end it a block over from its statue.
			int statued = Kit.waitFor(session, 600, () -> Kit.ask(session, server -> freezer.isRemoved() && statueOf(server.overworld(), freezer) != null));
			check(statued > 0, "a program's statue step left no statue: " + Kit.ask(session, server -> "golem "
				+ (freezer.isRemoved() ? "gone, " + freezer.getRemovalReason() : "still about") + " at " + freezer.position() + ", health " + freezer.getHealth()
				+ ", last failure " + Programs.lastFailure(freezer)));
			Kit.said("the statue is " + Kit.ask(session, server -> statueOf(server.overworld(), freezer).subtract(freezer.blockPosition()).toShortString())
				+ " from where its golem was last");
			Kit.said("a program's statue step turned its golem to a statue");
		});
		Kit.passed("Combat");
	}

	private static BlockPos statueOf(ServerLevel level, CopperGolem golem) {
		for (BlockPos pos : BlockPos.betweenClosed(golem.blockPosition().offset(-1, -1, -1), golem.blockPosition().offset(1, 1, 1))) {
			if (level.getBlockState(pos).is(net.minecraft.tags.BlockTags.COPPER_GOLEM_STATUES)) return pos.immutable();
		}
		return null;
	}

	private static CopperGolem armed(ServerLevel level, BlockPos at, Smoke.Session session) {
		CopperGolem golem = Kit.golem(level, at);
		golem.setAttached(Owners.OWNER, session.player().getUUID());
		golem.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.DIAMOND_SWORD));
		return golem;
	}

	/** A husk held where it stands: it fights back when hit, but does not wander off or come for the player. */
	private static Husk husk(ServerLevel level, BlockPos at) {
		Husk husk = EntityTypes.HUSK.create(level, EntitySpawnReason.COMMAND);
		check(husk != null, "no husk");
		husk.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0F, 0F);
		husk.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0);
		husk.setPersistenceRequired();
		level.addFreshEntity(husk);
		return husk;
	}

	private static void assign(CopperGolem golem, String text) {
		Program.Parsed parsed = Program.parse(text);
		check(parsed.ok(), "does not parse: " + parsed.problems());
		Programs.assign(golem, parsed.program());
	}

	private static String state(Smoke.Session session, CopperGolem golem, Husk husk) {
		return Kit.ask(session, server -> "golem at " + golem.blockPosition().toShortString() + " health " + golem.getHealth() + " holding "
			+ golem.getMainHandItem() + ", last failure " + Programs.lastFailure(golem) + "; husk at " + husk.blockPosition().toShortString()
			+ " health " + husk.getHealth() + " alive " + husk.isAlive());
	}

	private static String example(String name) {
		try (InputStream in = Combat.class.getResourceAsStream("/examples/" + name + ".golem")) {
			check(in != null, "no example " + name);
			return new String(in.readAllBytes(), StandardCharsets.UTF_8);
		} catch (IOException e) {
			throw new IllegalStateException(e);
		}
	}
}
