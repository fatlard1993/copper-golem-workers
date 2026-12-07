package justfatlard.copper_golem_workers.gametest;

import justfatlard.copper_golem_workers.Owners;
import justfatlard.copper_golem_workers.Programs;
import justfatlard.pandorical.api.PandoricalApi;
import justfatlard.pandorical.gametest.Smoke;
import justfatlard.pandorical.program.Program;
import justfatlard.pandorical.protocol.ScreenActionC2S;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.animal.golem.CopperGolem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

import static justfatlard.copper_golem_workers.gametest.Kit.check;

/**
 * The README's shopkeeper, a golem whose program says what a click does. A player holding an emerald is asked, on the dialog
 * screen, whether to swap it for a diamond; pressing Yes, the golem takes the emerald, files it in the
 * chest, fetches a diamond from the barrel and hands it over. An empty hand gets the other handler's
 * question, and walking away from it lets the golem go back to its routine. A golem with no on click
 * leaves a plain click to the game.
 */
public final class Clicks implements FabricClientGameTest {

	@Override
	public void runTest(ClientGameTestContext context) {
		Smoke.run(context, Kit.MOD_ID, session -> {
			Kit.prepare(session);
			Kit.command(session, "gamemode survival");
			String shopkeeper = example("shopkeeper");
			Object[] setup = Kit.ask(session, server -> {
				ServerLevel level = server.overworld();
				BlockPos center = Kit.yard(level, session.player().blockPosition().offset(0, 0, -40), 10, 6);
				Container chest = Kit.chest(level, center.offset(3, 0, 2));
				level.setBlockAndUpdate(center.offset(-3, 0, 2), Blocks.BARREL.defaultBlockState());
				Container barrel = Kit.containerAt(level, center.offset(-3, 0, 2));
				// One a slot, as a shop is stocked: a take takes a slot's whole stack.
				for (int slot = 0; slot < 4; slot++) barrel.setItem(slot, new ItemStack(Items.DIAMOND));
				CopperGolem shop = Kit.golem(level, center);
				shop.setAttached(Owners.OWNER, session.player().getUUID());
				Program.Parsed parsed = Program.parse(shopkeeper);
				check(parsed.ok(), "the shopkeeper does not parse: " + parsed.problems());
				Programs.assign(shop, parsed.program());
				CopperGolem plain = Kit.golem(level, center.offset(6, 0, -3));
				plain.setAttached(Owners.OWNER, session.player().getUUID());
				Programs.assign(plain, Program.parse("wait 20").program());
				session.player().teleportTo(center.getX() + 0.5, center.getY(), center.getZ() - 2.5);
				session.player().getInventory().clearContent();
				session.player().setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.EMERALD));
				return new Object[] {shop, plain, chest};
			});
			CopperGolem shop = (CopperGolem) setup[0];
			CopperGolem plain = (CopperGolem) setup[1];
			Container chest = (Container) setup[2];
			session.waitTicks(40);

			check(click(session, shop) != InteractionResult.PASS, "the shopkeeper left a click with an emerald to the game");
			check(Kit.waitFor(session, 100, () -> dialogOpen(session)) > 0, "no dialog opened for the emerald");
			press(session, "answer:0");
			int traded = Kit.waitFor(session, 900, () -> Kit.ask(session, server ->
				session.player().getInventory().countItem(Items.DIAMOND) == 1 && Kit.count(chest, Items.EMERALD) == 1));
			check(traded > 0, "no trade: the player has " + Kit.ask(session, server -> session.player().getInventory().countItem(Items.DIAMOND))
				+ " diamonds and the chest " + Kit.ask(session, server -> Kit.count(chest, Items.EMERALD)) + " emeralds; last failure "
				+ Kit.ask(session, server -> Programs.lastFailure(shop)));
			check(Kit.ask(session, server -> session.player().getInventory().countItem(Items.EMERALD) == 0), "the player still has the emerald");
			Kit.said("pressing Yes, the shopkeeper took the emerald to its chest and handed over a diamond in " + traded + " ticks");

			check(click(session, shop) != InteractionResult.PASS, "the shopkeeper left a click with an empty hand to the game");
			check(Kit.waitFor(session, 100, () -> dialogOpen(session)) > 0, "no dialog opened for an empty hand");
			Kit.ask(session, server -> {
				PandoricalApi.dialogs().close(session.player());
				return null;
			});
			session.waitTicks(10);
			check(!dialogOpen(session), "the dialog stayed open after the player walked away");
			check(Kit.ask(session, server -> Programs.lastFailure(shop)) == null, "walking away failed a step: "
				+ Kit.ask(session, server -> Programs.lastFailure(shop)));
			Kit.said("an empty hand got the other question, and walking away from it let the golem go");

			check(click(session, plain) == InteractionResult.PASS, "a golem with no on click took a plain click from the game");
			Kit.said("a golem with no on click left the click to the game");

			// A trade, with no trade screen installed: the price comes out of the player's hand, the rest stays there.
			CopperGolem trader = Kit.ask(session, server -> {
				ServerLevel level = server.overworld();
				CopperGolem golem = Kit.golem(level, shop.blockPosition().offset(-4, 0, -3));
				golem.setAttached(Owners.OWNER, session.player().getUUID());
				golem.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND, new ItemStack(Items.DIAMOND));
				Program.Parsed parsed = Program.parse("on click with emerald\ntrade diamond for 2 emerald\nend\nwait 20");
				check(parsed.ok(), "the trader does not parse: " + parsed.problems());
				Programs.assign(golem, parsed.program());
				session.player().getInventory().clearContent();
				session.player().setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.EMERALD, 3));
				check(!PandoricalApi.trades().available(session.player()), "a trade screen is installed: this checks the hand-to-hand trade");
				return golem;
			});
			session.waitTicks(40);
			check(click(session, trader) != InteractionResult.PASS, "the trader left a click with emeralds to the game");
			int swapped = Kit.waitFor(session, 300, () -> Kit.ask(session, server -> session.player().getInventory().countItem(Items.DIAMOND) == 1));
			check(swapped > 0, "no trade; last failure " + Kit.ask(session, server -> Programs.lastFailure(trader)));
			check(Kit.ask(session, server -> session.player().getInventory().countItem(Items.EMERALD) == 1), "the player did not keep the third emerald");
			check(Kit.ask(session, server -> trader.getMainHandItem().is(Items.EMERALD) && trader.getMainHandItem().getCount() == 2),
				"the trader holds " + Kit.ask(session, server -> trader.getMainHandItem()));
			Kit.said("a trade took two emeralds from the player's hand for the diamond in " + swapped + " ticks");

			// A screen written as a data file: shown on a click, its buttons answered by the choices naming them.
			CopperGolem smith = Kit.ask(session, server -> {
				ServerLevel level = server.overworld();
				CopperGolem golem = Kit.golem(level, shop.blockPosition().offset(4, 0, -3));
				golem.setAttached(Owners.OWNER, session.player().getUUID());
				golem.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND, new ItemStack(Items.DIAMOND));
				Program.Parsed parsed = Program.parse("on click\nshow copper_golem_workers_test:forge\nchoice take\ngive diamond to clicker\nend\nend\nwait 20");
				check(parsed.ok(), "the smith does not parse: " + parsed.problems());
				Programs.assign(golem, parsed.program());
				session.player().getInventory().clearContent();
				check(PandoricalApi.screenFiles().exists(net.minecraft.resources.Identifier.parse("copper_golem_workers_test:forge")),
					"the forge screen file was not read: " + PandoricalApi.screenFiles().ids());
				return golem;
			});
			session.waitTicks(40);
			check(click(session, smith) != InteractionResult.PASS, "the smith left the click to the game");
			int shown = Kit.waitFor(session, 200, () -> screenOpen(session, "pandorical_shown:"));
			check(shown > 0, "no screen file shown; last failure " + Kit.ask(session, server -> Programs.lastFailure(smith)));
			press(session, "hello");
			session.waitTicks(10);
			check(screenOpen(session, "pandorical_shown:"), "pressing the screen's text, no button, closed it");
			press(session, "take");
			int given = Kit.waitFor(session, 300, () -> Kit.ask(session, server -> session.player().getInventory().countItem(Items.DIAMOND) == 1));
			check(given > 0, "pressing Take it gave nothing; last failure " + Kit.ask(session, server -> Programs.lastFailure(smith)));
			check(!screenOpen(session, "pandorical_shown:"), "the shown screen stayed open after its button");
			Kit.said("a screen file opened on a click, and its Take it button ran the choice that gave the diamond, in " + given + " ticks");

			// A button no choice names: the screen closes and the run goes on past the end, failing nothing.
			Kit.ask(session, server -> {
				smith.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND, new ItemStack(Items.DIAMOND));
				return null;
			});
			session.waitTicks(40);
			check(click(session, smith) != InteractionResult.PASS, "the smith left the second click to the game");
			check(Kit.waitFor(session, 200, () -> screenOpen(session, "pandorical_shown:")) > 0, "no screen file shown the second time");
			press(session, "leave");
			session.waitTicks(40);
			check(!screenOpen(session, "pandorical_shown:"), "the screen stayed open after a button no choice names");
			check(Kit.ask(session, server -> session.player().getInventory().countItem(Items.DIAMOND) == 1), "a button no choice names gave a diamond anyway");
			check(Kit.ask(session, server -> Programs.lastFailure(smith)) == null, "a button no choice names failed the run: "
				+ Kit.ask(session, server -> Programs.lastFailure(smith)));
			Kit.said("a button no choice names closed the screen and went on past the end");

			// A screen nobody wrote: the run stops, saying where the file was looked for.
			CopperGolem lost = Kit.ask(session, server -> {
				CopperGolem golem = Kit.golem(server.overworld(), shop.blockPosition().offset(4, 0, 3));
				golem.setAttached(Owners.OWNER, session.player().getUUID());
				Program.Parsed parsed = Program.parse("on click\nshow copper_golem_workers_test:nowhere\nend\nend\nwait 20");
				check(parsed.ok(), "the lost golem does not parse: " + parsed.problems());
				Programs.assign(golem, parsed.program());
				return golem;
			});
			session.waitTicks(40);
			check(click(session, lost) != InteractionResult.PASS, "the lost golem left the click to the game");
			int failed = Kit.waitFor(session, 200, () -> Kit.ask(session, server -> Programs.lastFailure(lost)) != null);
			String why = Kit.ask(session, server -> String.valueOf(Programs.lastFailure(lost)));
			check(failed > 0 && why.contains("data/copper_golem_workers_test/pandorical/screens/nowhere.json"), "a missing screen failed with " + why);
			check(!screenOpen(session, "pandorical_shown:"), "a missing screen opened something");
			Kit.said("a missing screen stopped the run: " + why);
		});
		Kit.passed("Clicks");
	}

	private static String example(String name) {
		try (java.io.InputStream in = Clicks.class.getResourceAsStream("/examples/" + name + ".golem")) {
			check(in != null, "no example " + name);
			return new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
		} catch (java.io.IOException e) {
			throw new IllegalStateException(e);
		}
	}

	private static InteractionResult click(Smoke.Session session, CopperGolem golem) {
		return Kit.ask(session, server -> {
			ServerPlayer player = session.player();
			check(!player.isShiftKeyDown(), "the player is sneaking");
			return UseEntityCallback.EVENT.invoker().interact(player, player.level(), InteractionHand.MAIN_HAND, golem, null);
		});
	}

	private static boolean dialogOpen(Smoke.Session session) {
		return screenOpen(session, "pandorical_dialog:");
	}

	private static boolean screenOpen(Smoke.Session session, String kind) {
		return Kit.ask(session, server -> {
			String screen = PandoricalApi.screensImpl().openScreenId(session.player().getUUID());
			return screen != null && screen.startsWith(kind);
		});
	}

	/** Sends what the client sends when a dialog's button is pressed. */
	private static void press(Smoke.Session session, String component) {
		Kit.ask(session, server -> {
			ServerPlayer player = session.player();
			String screen = PandoricalApi.screensImpl().openScreenId(player.getUUID());
			PandoricalApi.screensImpl().handleAction(player, new ScreenActionC2S(screen, component, "click", java.util.Map.of()));
			return null;
		});
	}
}
