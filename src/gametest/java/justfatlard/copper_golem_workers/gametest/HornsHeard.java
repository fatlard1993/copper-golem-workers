package justfatlard.copper_golem_workers.gametest;

import java.util.Map;
import justfatlard.copper_golem_workers.Library;
import justfatlard.copper_golem_workers.Owners;
import justfatlard.copper_golem_workers.ProgramScreen;
import justfatlard.copper_golem_workers.Programs;
import justfatlard.pandorical.api.PandoricalApi;
import justfatlard.pandorical.gametest.Smoke;
import justfatlard.pandorical.program.Program;
import justfatlard.pandorical.protocol.ScreenActionC2S;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.animal.golem.CopperGolem;
import net.minecraft.world.item.Instrument;
import net.minecraft.world.item.InstrumentItem;
import net.minecraft.world.item.ItemCooldowns;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.LeverBlock;

import static justfatlard.copper_golem_workers.gametest.Kit.check;

/**
 * Golems answer goat horns: any horn, one call, a data pack's own by its id, within that horn's own range
 * and never while it cools down. Clicker is whoever blew it, near or far. A golem asking somebody a
 * question is not called away, one whose program says nothing of horns or was taken away does nothing,
 * and the editor marks a call there is no horn for. Each golem flips a lever at its feet to show what it heard.
 */
public final class HornsHeard implements FabricClientGameTest {
	private static final String BUGLE = "copper_golem_workers_test:bugle";

	private Smoke.Session session;
	private BlockPos center;

	@Override
	public void runTest(ClientGameTestContext context) {
		Smoke.run(context, Kit.MOD_ID, running -> {
			this.session = running;
			Kit.prepare(running);
			Kit.command(running, "gamemode survival");
			this.center = Kit.ask(running, server -> Kit.yard(server.overworld(), running.player().blockPosition().offset(0, 0, -40), 24, 4));
			this.stand(0);
			this.calls();
			this.range();
			this.blower();
			this.busy();
			this.takenAway();
			this.gate();
			this.editor(context);
		});
		Kit.passed("HornsHeard");
	}

	private void calls() {
		BlockPos ponder = this.lever(-3, 2), any = this.lever(-1, 2), clicked = this.lever(-2, 1), silent = this.lever(2, 2);
		CopperGolem both = this.golem(-2, 2, "on horn ponder\n" + use(ponder) + "end\non click\n" + use(clicked) + "end\non horn sing\n" + use(any) + "end\nwait 20");
		CopperGolem deaf = this.golem(3, 2, "on click\n" + use(silent) + "end\nwait 20");
		// Given its program a moment ago, not after the rest a golem new to the world takes.
		this.session.waitTicks(10);

		this.blow("ponder");
		this.flips(ponder, "on horn ponder did not answer a Ponder horn; " + this.why(both));
		this.idle();
		check(!this.on(any) && !this.on(clicked), "a Ponder horn ran more than on horn ponder's lines");
		check(!this.on(silent), "a golem with no on horn answered a horn");

		// The same horn again, cooling down: the game plays nothing.
		check(!this.use().consumesAction(), "a horn on cooldown was used");
		this.idle();
		check(this.on(ponder), "a horn on cooldown was heard");

		this.blow("seek");
		this.idle();
		check(this.on(ponder) && !this.on(any), "a Seek horn set off lines for another call");
		this.blow("sing");
		this.flips(any, "on horn sing did not answer a Sing horn; " + this.why(both));

		Kit.ask(this.session, server -> UseEntityCallback.EVENT.invoker().interact(this.session.player(), this.session.player().level(), InteractionHand.MAIN_HAND, both, null));
		this.flips(clicked, "on click did not answer in a program with an on horn; " + this.why(both));
		Kit.said("a golem answered each call with its own lines and a click with its, a wrong horn and one cooling down with none, and one with no on horn nothing");
		this.clear(both, deaf);
	}

	/** The bugle carries 12 blocks, where the game's own horns carry 256. */
	private void range() {
		BlockPos bugle = this.lever(-19, 2), bare = this.lever(-17, 2);
		CopperGolem named = this.golem(-20, 2, "on horn " + BUGLE + "\n" + use(bugle) + "end\nwait 20");
		CopperGolem any = this.golem(-18, 2, "on horn\n" + use(bare) + "end\nwait 20");
		this.session.waitTicks(10);
		this.stand(0);
		this.blow(BUGLE);
		this.idle();
		check(!this.on(bugle) && !this.on(bare), "a horn that carries 12 blocks was heard from 18");
		this.stand(-10);
		this.blow(BUGLE);
		this.flips(bugle, "a data pack's horn was not answered by its id, 10 blocks off; " + this.why(named));
		this.flips(bare, "on horn did not answer a data pack's horn; " + this.why(any));
		this.idle();

		// An instrument written on the item itself has no id: any horn, and no named one.
		this.hold(Holder.direct(new Instrument(SoundEvents.GOAT_HORN_SOUND_VARIANTS.get(1), 1F, 32F, 0, Component.literal("Whistle"))));
		check(this.use().consumesAction(), "the whistle did not sound");
		this.session.waitTicks(60);
		check(!this.on(bare), "on horn did not answer an instrument with no id");
		check(this.on(bugle), "a named on horn answered an instrument with no id");
		this.stand(20);
		this.blow("dream");
		this.flips(bare, "one of the game's horns was not heard from 38 blocks; " + this.why(any));
		Kit.said("a horn is heard as far as it carries, a data pack's by its id");
		this.clear(named, any);
	}

	private void blower() {
		// Walled in, so that nobody outside is ever at hand.
		Kit.ask(this.session, server -> {
			for (int z = -4; z <= 4; z++) for (int y = 0; y < 3; y++) server.overworld().setBlockAndUpdate(this.center.offset(6, y, z), Blocks.GLASS.defaultBlockState());
			return null;
		});
		BlockPos after = this.lever(12, 2);
		CopperGolem giver = this.golem(10, 0, "on horn feel\ngive diamond to clicker\nend\non horn call\nask Did you call?\nchoice Yes\nend\n" + use(after) + "end\nwait 20");
		this.diamond(giver);
		this.session.waitTicks(10);
		this.stand(16);
		Kit.ask(this.session, server -> {
			this.session.player().getInventory().clearContent();
			return null;
		});
		this.blow("feel");
		check(Kit.waitFor(this.session, 300, () -> this.session.player().getInventory().countItem(Items.DIAMOND) == 1) > 0,
			"clicker was not whoever blew the horn: no diamond came; " + this.why(giver));

		this.diamond(giver);
		this.stand(-12);
		this.blow("feel");
		check(Kit.waitFor(this.session, 600, () -> Programs.lastFailure(giver) != null) > 0, "a give to somebody out of reach never failed");
		check(this.why(giver).contains("it could not get to the player who clicked"), "a give to somebody out of reach stopped at " + this.why(giver));

		// Home and rested first. Nobody 20 blocks off is shown a question, not even for the tick it takes to close it.
		this.session.waitTicks(400);
		this.blow("call");
		for (int tick = 0; tick < 60; tick++) {
			this.session.waitTicks(1);
			check(!this.asked(), "a question opened on the screen of somebody far off");
		}
		this.flips(after, "an ask to somebody far off did not go on past its end; " + this.why(giver));
		Kit.said("clicker is whoever blew the horn: handed a diamond at hand, and out of reach the give failed and the ask was passed over");
		this.clear(giver);
	}

	private void busy() {
		BlockPos horn = this.lever(-2, -2);
		CopperGolem asking = this.golem(-1, -2, "on click\nask Well?\nchoice Yes\nend\nend\non horn\n" + use(horn) + "end\nwait 20");
		this.session.waitTicks(10);
		this.stand(0);
		Kit.ask(this.session, server -> UseEntityCallback.EVENT.invoker().interact(this.session.player(), this.session.player().level(), InteractionHand.MAIN_HAND, asking, null));
		check(Kit.waitFor(this.session, 100, this::asked) > 0, "the golem asked nothing");
		this.blow("ponder");
		this.idle();
		check(this.asked(), "a horn took an open question off its player's screen");
		check(!this.on(horn), "a horn called away a golem asking somebody a question");
		Kit.ask(this.session, server -> {
			PandoricalApi.dialogs().close(this.session.player());
			return null;
		});
		this.idle();
		check(!this.on(horn), "a horn blown while it was busy was answered after");
		this.blow("ponder");
		this.flips(horn, "a golem done asking did not answer a horn; " + this.why(asking));
		Kit.said("a golem asking somebody a question was not called away");
		this.clear(asking);
	}

	private void takenAway() {
		BlockPos horn = this.lever(1, 2);
		String program = "on horn\n" + use(horn) + "end\nwait 20";
		CopperGolem golem = this.golem(2, 2, program);
		this.session.waitTicks(40);
		Kit.ask(this.session, server -> {
			Programs.clear(golem);
			return null;
		});
		this.session.waitTicks(200);
		this.blow("ponder");
		this.idle();
		Kit.ask(this.session, server -> {
			Programs.assign(golem, Program.parse(program).program());
			return null;
		});
		this.idle();
		check(!this.on(horn), "a horn blown while it had no program was kept until it had one again");
		this.clear(golem);
	}

	/** The example, as written. */
	private void gate() {
		BlockPos at = this.center.offset(3, 0, -2);
		Kit.ask(this.session, server -> server.overworld().setBlockAndUpdate(at, Blocks.OAK_FENCE_GATE.defaultBlockState()));
		CopperGolem keeper = this.golem(3, 0, Kit.example("horn-gate"));
		this.session.waitTicks(40);
		check(!this.open(at), "the gate opened to nothing");
		this.blow("yearn");
		check(Kit.waitFor(this.session, 100, () -> this.open(at)) > 0, "the gate did not open to a horn; " + this.why(keeper));
		check(Kit.waitFor(this.session, 200, () -> !this.open(at)) > 0, "the gate did not shut after; " + this.why(keeper));
		check(this.why(keeper).equals("null"), "the gate's keeper failed: " + this.why(keeper));
		Kit.said("a gate opened to a horn, and shut after");
		this.clear(keeper);
	}

	private void editor(ClientGameTestContext context) {
		CopperGolem golem = this.golem(0, 1, "wait 20");
		Kit.ask(this.session, server -> {
			ProgramScreen.open(this.session.player(), golem);
			return null;
		});
		this.press("new", Map.of());
		this.press("name", Map.of("text", "Called ferry"));
		this.press("add:on horn", Map.of());
		this.press("add:wait", Map.of());
		this.press("f:0:0", Map.of("text", "pondr"));
		this.press("save", Map.of());
		check(Kit.ask(this.session, server -> Library.own(this.session.player()).isEmpty()), "a program with a horn there is not was saved");
		this.session.waitTicks(10);
		context.takeScreenshot(TestScreenshotOptions.of("horn-editor-bad").withSize(1280, 720).disableCounterPrefix());
		this.press("f:0:0", Map.of("text", "ponder"));
		this.press("save", Map.of());
		String kept = Kit.ask(this.session, server -> Library.own(this.session.player()).isEmpty() ? "nothing" : Library.own(this.session.player()).getFirst().text());
		check(Program.parse(kept).program().print().equals("on horn ponder\n  wait 20\nend\n"), "the editor kept " + kept);
		this.session.waitTicks(10);
		context.takeScreenshot(TestScreenshotOptions.of("horn-editor").withSize(1280, 720).disableCounterPrefix());
		this.press("close", Map.of());
		Kit.said("the editor marked a call there is no horn for, and kept the line once it was right");
	}

	private BlockPos lever(int x, int z) {
		BlockPos at = this.center.offset(x, 0, z);
		Kit.ask(this.session, server -> server.overworld().setBlockAndUpdate(at, Blocks.LEVER.defaultBlockState()
			.setValue(LeverBlock.FACE, net.minecraft.world.level.block.state.properties.AttachFace.FLOOR)));
		return at;
	}

	private static String use(BlockPos at) {
		return "use " + at.getX() + " " + at.getY() + " " + at.getZ() + "\n";
	}

	private CopperGolem golem(int x, int z, String program) {
		CopperGolem golem = Kit.ask(this.session, server -> Kit.golem(server.overworld(), this.center.offset(x, 0, z)));
		// On its feet, still in the rest a golem new to the world takes.
		this.session.waitTicks(5);
		return Kit.ask(this.session, server -> {
			check(golem.onGround(), "the golem is not on its feet");
			golem.setAttached(Owners.OWNER, this.session.player().getUUID());
			Program.Parsed parsed = Program.parse(program);
			check(parsed.ok(), program + " does not parse: " + parsed.problems());
			Programs.assign(golem, parsed.program());
			return golem;
		});
	}

	private void diamond(CopperGolem golem) {
		Kit.ask(this.session, server -> {
			golem.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.DIAMOND));
			return null;
		});
	}

	private void clear(CopperGolem... golems) {
		Kit.ask(this.session, server -> {
			for (CopperGolem golem : golems) golem.discard();
			return null;
		});
	}

	private void stand(int x) {
		Kit.ask(this.session, server -> {
			this.session.player().teleportTo(this.center.getX() + x + 0.5, this.center.getY(), this.center.getZ() - 0.5);
			return null;
		});
		this.session.waitTicks(5);
	}

	/** Blows a horn as a player does, rested: one of the game's by its call, another by its id. */
	private void blow(String call) {
		Identifier id = Identifier.parse(call.contains(":") ? call : call + "_goat_horn");
		this.hold(Kit.ask(this.session, server -> server.registryAccess().lookupOrThrow(Registries.INSTRUMENT).getOrThrow(ResourceKey.create(Registries.INSTRUMENT, id))));
		check(this.use().consumesAction(), call + " did not sound");
	}

	private void hold(Holder<Instrument> instrument) {
		Kit.ask(this.session, server -> {
			ServerPlayer player = this.session.player();
			ItemStack horn = InstrumentItem.create(Items.GOAT_HORN, instrument);
			ItemCooldowns cooldowns = player.getCooldowns();
			cooldowns.removeCooldown(cooldowns.getCooldownGroup(horn));
			player.stopUsingItem();
			player.setItemInHand(InteractionHand.OFF_HAND, horn);
			return null;
		});
	}

	private InteractionResult use() {
		return Kit.ask(this.session, server -> {
			ServerPlayer player = this.session.player();
			return player.gameMode.useItem(player, player.level(), player.getItemInHand(InteractionHand.OFF_HAND), InteractionHand.OFF_HAND);
		});
	}

	private void flips(BlockPos lever, String otherwise) {
		boolean was = this.on(lever);
		check(was || Kit.waitFor(this.session, 200, () -> this.on(lever)) > 0, otherwise);
	}

	private void idle() {
		this.session.waitTicks(60);
	}

	private boolean on(BlockPos lever) {
		return Kit.ask(this.session, server -> server.overworld().getBlockState(lever).getValue(LeverBlock.POWERED));
	}

	private boolean open(BlockPos gate) {
		return Kit.ask(this.session, server -> server.overworld().getBlockState(gate).getValue(FenceGateBlock.OPEN));
	}

	private boolean asked() {
		return Kit.ask(this.session, server -> {
			String screen = PandoricalApi.screensImpl().openScreenId(this.session.player().getUUID());
			return screen != null && screen.startsWith("pandorical_dialog:");
		});
	}

	private String why(CopperGolem golem) {
		return Kit.ask(this.session, server -> String.valueOf(Programs.lastFailure(golem)));
	}

	private void press(String component, Map<String, String> data) {
		Kit.ask(this.session, server -> {
			ServerPlayer player = this.session.player();
			String screen = PandoricalApi.screensImpl().openScreenId(player.getUUID());
			check(screen != null, "the program screen is not open for " + component);
			PandoricalApi.screensImpl().handleAction(player, new ScreenActionC2S(screen, component, "click", data));
			return null;
		});
	}
}
