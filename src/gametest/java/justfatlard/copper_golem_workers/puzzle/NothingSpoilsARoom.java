package justfatlard.copper_golem_workers.puzzle;

import java.util.ArrayList;
import java.util.List;
import justfatlard.copper_golem_workers.Programs;
import justfatlard.copper_golem_workers.Statues;
import justfatlard.pandorical.gametest.Smoke;
import justfatlard.pandorical.program.Program;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.animal.golem.CopperGolem;
import net.minecraft.world.entity.animal.sheep.Sheep;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import static justfatlard.copper_golem_workers.puzzle.Match.ask;
import static justfatlard.copper_golem_workers.puzzle.Match.check;

/**
 * No one wrong move leaves a level that cannot be won: the player's hands take nothing from the golem or
 * the floor and hurt nothing, the golem cannot be made a statue, nobody is left shut in the pen, and an
 * emerald spent on half a trade is back in the player's hand with the next program given, beside whatever is their own.
 * A golem clicked as soon as it has its program does what it was clicked for.
 */
public final class NothingSpoilsARoom implements FabricClientGameTest {
	/** Every way found to spoil a room, told together: one does not hide the next. */
	private final List<String> spoiled = new ArrayList<>();

	@Override
	public void runTest(ClientGameTestContext context) {
		this.spoiled.clear();
		Smoke.run(context, "copper-golem-workers-justfatlard", session -> {
			Room shearing = Match.play(session, 6);
			ask(session, server -> {
				ServerPlayer player = session.player();
				CopperGolem golem = shearing.golems().getFirst();
				golem.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.SHEARS));
				unless(UseEntityCallback.EVENT.invoker().interact(player, player.level(), InteractionHand.MAIN_HAND, golem, null) == InteractionResult.FAIL,
					"a player can take what the golem holds, and never give it back");
				Sheep sheep = shearing.within(Sheep.class, 0, 0, 12, 8).getFirst();
				unless(AttackEntityCallback.EVENT.invoker().interact(player, player.level(), InteractionHand.MAIN_HAND, sheep, null) == InteractionResult.FAIL,
					"a player can hit the level's sheep");
				unless(!Statues.become(shearing.level(), golem), "the level's golem can be made a statue nobody there may break");
				ItemEntity wool = new ItemEntity(shearing.level(), player.getX(), player.getY(), player.getZ(), new ItemStack(Items.WOOL.pick(net.minecraft.world.item.DyeColor.WHITE)));
				wool.setNoPickUpDelay();
				shearing.level().addFreshEntity(wool);
				Sheep stray = net.minecraft.world.entity.EntityTypes.SHEEP.create(shearing.level(), net.minecraft.world.entity.EntitySpawnReason.NATURAL);
				stray.snapTo(golem.position());
				shearing.level().addFreshEntity(stray);
				return null;
			});
			session.waitTicks(20);
			Match.waitFor(session, 100, () -> shearing.within(Sheep.class, 0, 0, 12, 8).size() == 3);
			int flock = ask(session, server -> shearing.within(Sheep.class, 0, 0, 12, 8).size());
			unless(flock == 3, "a sheep from outside is in the room with the level's three: " + flock + " in there");
			unless(ask(session, server -> session.player().getInventory().isEmpty()), "a player walking over the wool took it");
			leave(session);

			Room pen = Match.play(session, 4);
			ask(session, server -> {
				BlockPos inside = pen.at(10, 0, 2);
				session.player().teleportTo(inside.getX() + 0.5, inside.getY(), inside.getZ() + 0.5);
				return null;
			});
			unless(Match.waitFor(session, 1200, () -> !Puzzles.shutIn(pen, session.player())) >= 0, "a player is left shut in the pen");
			leave(session);

			Room shop = Match.play(session, 8);
			// As in a match that lets people keep what they carry.
			ask(session, server -> session.player().getInventory().add(new ItemStack(Items.BREAD, 7)));
			CopperGolem keeper = ask(session, server -> {
				CopperGolem golem = shop.golems().getFirst();
				Programs.assign(golem, Program.parse("on click with emerald\ntake emerald from clicker\nput emerald into nearest chest\nend").program());
				return golem;
			});
			session.waitTicks(60);
			trade(session, keeper);
			check(Match.waitFor(session, 600, () -> shop.count(3, 2, Items.EMERALD) == 1) >= 0, "the emerald was never spent, so this proves nothing");
			ask(session, server -> {
				Programs.assign(keeper, Program.parse(Puzzles.ALL.get(7).answers().getFirst()).program());
				return null;
			});
			session.waitTicks(60);
			ask(session, server -> {
				unless(session.player().getInventory().contains(stack -> stack.is(Items.EMERALD)), "the emerald spent on half a trade did not come back with the next program");
				unless(shop.count(3, 2, Items.EMERALD) == 0 && shop.count(9, 2, Items.DIAMOND) == 1, "the shop did not go back to how it started");
				unless(session.player().getInventory().countItem(Items.BREAD) == 7, "the room going back took what was the player's own");
				unless(Programs.of(keeper).text().contains("give diamond"), "the golem lost the program it was just given");
				return null;
			});

			ask(session, server -> {
				Programs.assign(keeper, Program.parse(Puzzles.ALL.get(7).answers().getFirst() + "\nwait 5").program());
				return null;
			});
			session.waitTicks(1);
			trade(session, keeper);
			unless(Match.waitFor(session, 1200, () -> justfatlard.pvp_dimensions.arena.Levels.solved(session.player(), GolemPuzzles.ID) >= 8) >= 0,
				"a trade begun as soon as the golem has its program is never finished: the emerald is " + ask(session, server ->
					session.player().getInventory().contains(stack -> stack.is(Items.EMERALD)) ? "back in the player's hand" : "gone"));
			check(this.spoiled.isEmpty(), "a room can be spoiled: " + this.spoiled);
		});
		System.out.println("[copper-golem-workers test] PASSED NothingSpoilsARoom");
	}

	/** The golem right-clicked, from beside it, with the level's emerald. */
	private static void trade(Smoke.Session session, CopperGolem keeper) {
		ask(session, server -> {
			ServerPlayer player = session.player();
			player.closeContainer();
			player.teleportTo(keeper.getX(), keeper.getY(), keeper.getZ() + 1.5);
			int slot = java.util.stream.IntStream.range(0, 9).filter(i -> player.getInventory().getItem(i).is(Items.EMERALD)).findFirst().orElse(-1);
			check(slot >= 0, "the level gave no emerald");
			player.getInventory().setSelectedSlot(slot);
			UseEntityCallback.EVENT.invoker().interact(player, player.level(), InteractionHand.MAIN_HAND, keeper, null);
			return null;
		});
	}

	private void unless(boolean holds, String spoils) {
		if (!holds) this.spoiled.add(spoils);
	}

	private static void leave(Smoke.Session session) {
		ask(session, server -> {
			server.getCommands().performPrefixedCommand(session.player().createCommandSourceStack(), "pvp leave");
			return null;
		});
		session.waitTicks(60);
	}
}
