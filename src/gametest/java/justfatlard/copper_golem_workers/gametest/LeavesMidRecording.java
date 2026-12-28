package justfatlard.copper_golem_workers.gametest;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.ServerSocket;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.Properties;
import java.util.function.Supplier;

import justfatlard.copper_golem_workers.Possession;
import justfatlard.pandorical.api.PandoricalApi;
import justfatlard.pandorical.gametest.Smoke;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.animal.golem.CopperGolem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import static justfatlard.copper_golem_workers.gametest.Kit.check;

/**
 * A player whose connection drops while they are a golem comes back as themselves, with their own things
 * and where they stood, and the golem keeps what they held for it. That is the server's own thread's to do,
 * so nothing of it moves while that thread is held. One who drops while a gate holds them, their things
 * still to be given back, is left where the gate has them, though the gate lets go of them as they drop.
 */
public final class LeavesMidRecording implements FabricClientGameTest {
	/** Who the stand-in gate holds: from their join until they drop, as spawn-lock's does. */
	private static volatile UUID held;
	private static volatile boolean gated;
	private static boolean registered;

	@Override
	public void runTest(ClientGameTestContext context) {
		if (!Smoke.full()) return;
		if (!registered) {
			PandoricalApi.heldWhile(player -> player.getUUID().equals(held));
			ServerPlayConnectionEvents.JOIN.register((handler, sender, s) -> { if (gated) held = handler.getPlayer().getUUID(); });
			ServerPlayConnectionEvents.DISCONNECT.register((handler, s) -> held = null);
			registered = true;
		}
		try (TestDedicatedServerContext server = context.worldBuilder().createServer(onFreePort())) {
			try {
				recording(context, server);
				gate(context, server);
			} finally {
				gated = false;
				held = null;
			}
		}
		Kit.passed("LeavesMidRecording");
	}

	private static void recording(ClientGameTestContext context, TestDedicatedServerContext server) {
		TestDedicatedServerConnection connection = server.connect();
		connection.waitForChunksRender();
		ServerPlayer player = server.computeOnServer(s -> connection.getServerPlayer());
		Vec3 stood = server.computeOnServer(s -> player.position());
		CopperGolem golem = server.computeOnServer(s -> {
			player.getInventory().clearContent();
			player.getInventory().setItem(3, new ItemStack(Items.DIAMOND, 5));
			CopperGolem made = Kit.golem(s.overworld(), player.blockPosition().offset(2, 0, 0));
			check(Possession.start(player, made), "the player did not become the golem");
			player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BRICK, 3));
			return made;
		});
		context.waitTicks(5);
		String wrong = dropHeld(context, server, player, () ->
			Possession.isPossessing(player) ? null : "the recording was ended off the server's thread");
		server.runOnServer(s -> check(golem.getMainHandItem().is(Items.BRICK) && golem.getMainHandItem().getCount() == 3,
			"the golem holds " + golem.getMainHandItem() + ", not the 3 bricks"));

		try (TestDedicatedServerConnection again = server.connect()) {
			again.waitForChunksRender();
			server.runOnServer(s -> {
				ServerPlayer back = again.getServerPlayer();
				check(!Possession.isPossessing(back) && !back.hasAttached(Possession.STASH), "back, the player is not wholly themselves");
				check(back.getInventory().getItem(3).is(Items.DIAMOND) && back.getInventory().countItem(Items.DIAMOND) == 5
					&& back.getInventory().countItem(Items.BRICK) == 0, "back, the player's things are not as they were");
				check(back.position().distanceTo(stood) < 1.0, "back, the player is at " + back.position() + ", not where they stood");
			});
		}
		check(wrong == null, wrong);
	}

	private static void gate(ClientGameTestContext context, TestDedicatedServerContext server) {
		gated = true;
		TestDedicatedServerConnection connection = server.connect();
		connection.waitForChunksRender();
		ServerPlayer player = server.computeOnServer(s -> connection.getServerPlayer());
		Vec3 pen = server.computeOnServer(s -> {
			player.getInventory().clearContent();
			List<ItemStack> items = new ArrayList<>();
			items.add(new ItemStack(Items.DIAMOND, 5));
			player.setAttached(Possession.STASH, new Possession.Stash(UUID.randomUUID(), s.overworld().dimension(),
				player.position().add(12, 0, 0), items, 0, java.util.Optional.empty()));
			Possession.arrived(player);
			return player.position();
		});
		dropHeld(context, server, player, () -> null);
		try (TestDedicatedServerConnection again = server.connect()) {
			again.waitForChunksRender();
			context.waitTicks(20);
			server.runOnServer(s -> {
				ServerPlayer back = again.getServerPlayer();
				check(back.position().distanceTo(pen) < 2.0, "dropping at the gate moved the player out of it, to " + back.position());
				check(back.hasAttached(Possession.STASH) && back.getInventory().countItem(Items.DIAMOND) == 0,
					"dropping at the gate gave the player their things");
			});
		}
	}

	/**
	 * Cuts the player's connection while the server's own thread is held, and gives what was wrong by the
	 * end of the hold, or null. What the drop does off that thread is done by then; what waits for it is not.
	 */
	private static @Nullable String dropHeld(ClientGameTestContext context, TestDedicatedServerContext server,
			ServerPlayer player, Supplier<@Nullable String> undone) {
		String wrong = server.computeOnServer(s -> {
			Minecraft.getInstance().getConnection().getConnection().disconnect(Component.literal("cut"));
			for (int i = 0; i < 100 && player.connection.isAcceptingMessages(); i++) sleep(50);
			check(!player.connection.isAcceptingMessages(), "the server never saw the connection drop: the scene is wrong");
			sleep(500);
			return undone.get();
		});
		context.waitFor(client -> client.level == null);
		context.waitTicks(20);
		context.setScreen(TitleScreen::new);
		server.runOnServer(s -> check(s.getPlayerList().getPlayers().isEmpty(), "the player is still on"));
		return wrong;
	}

	private static void sleep(long millis) {
		try {
			Thread.sleep(millis);
		} catch (InterruptedException e) {
			throw new AssertionError(e);
		}
	}

	/** Not the default port: a real server may be running beside the test. */
	private static Properties onFreePort() {
		Properties properties = new Properties();
		try (ServerSocket socket = new ServerSocket(0)) {
			properties.setProperty("server-port", String.valueOf(socket.getLocalPort()));
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
		return properties;
	}
}
