package justfatlard.copper_golem_workers.puzzle;

import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import java.util.function.Function;
import justfatlard.copper_golem_workers.Owners;
import justfatlard.copper_golem_workers.Possession;
import justfatlard.pandorical.gametest.Smoke;
import justfatlard.pvp_dimensions.api.GameRun;
import justfatlard.pvp_dimensions.arena.Levels;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.animal.golem.CopperGolem;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** A match of the golem puzzles really being played, in its own arena, for the tests that need the game round a room. */
public final class Match {
	private Match() {}

	/** Into a match by the command, at a level, and beside its first golem; the room it is played in. */
	static Room play(Smoke.Session session, int level) {
		ask(session, server -> {
			for (int solved = 1; solved < level; solved++) Levels.solve(session.player(), GolemPuzzles.ID, solved);
			ServerPlayer player = session.player();
			server.getCommands().performPrefixedCommand(player.createCommandSourceStack(), "pvp play " + GolemPuzzles.ID + " " + level);
			return null;
		});
		check(waitFor(session, 1200, () -> GameRun.of(session.player()) != null && !room(session.player()).golems().isEmpty()) >= 0,
			"no match of the golem puzzles began");
		session.waitTicks(20);
		return ask(session, server -> room(session.player()));
	}

	static Room room(ServerPlayer player) {
		GameRun run = GameRun.of(player);
		return Room.around(run.level(), run.center());
	}

	static int solved(Smoke.Session session) {
		return ask(session, server -> Levels.solved(session.player(), GolemPuzzles.ID));
	}

	/** Beside the golem and being it, as Record does. */
	static CopperGolem record(Smoke.Session session) {
		return ask(session, server -> {
			ServerPlayer player = session.player();
			CopperGolem golem = room(player).golems().getFirst();
			player.closeContainer();
			golem.setAttached(Owners.OWNER, player.getUUID());
			player.teleportTo(room(player).level(), golem.getX(), golem.getY(), golem.getZ() + 2, Set.of(), 180F, 0F, true);
			check(Possession.start(player, golem), "the golem could not be recorded");
			return golem;
		});
	}

	static void use(ServerPlayer player, BlockPos pos) {
		UseBlockCallback.EVENT.invoker().interact(player, player.level(), InteractionHand.MAIN_HAND,
			new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false));
	}

	public static ServerPlayer somebodyElse(MinecraftServer server, String name) {
		var profile = new com.mojang.authlib.GameProfile(UUID.randomUUID(), name);
		ServerPlayer player = new ServerPlayer(server, server.overworld(), profile, net.minecraft.server.level.ClientInformation.createDefault());
		var link = new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND);
		new io.netty.channel.embedded.EmbeddedChannel(link);
		server.getPlayerList().placeNewPlayer(link, player, net.minecraft.server.network.CommonListenerCookie.createInitial(profile, false));
		return player;
	}

	static int waitFor(Smoke.Session session, int most, BooleanSupplier done) {
		for (int waited = 0; waited < most; waited += 20) {
			if (ask(session, server -> done.getAsBoolean())) return waited;
			session.waitTicks(20);
		}
		return -1;
	}

	static <T> T ask(Smoke.Session session, Function<MinecraftServer, T> question) {
		AtomicReference<T> answer = new AtomicReference<>();
		session.onServer(server -> answer.set(question.apply(server)));
		return answer.get();
	}

	static void check(boolean holds, String otherwise) {
		if (!holds) throw new AssertionError(otherwise);
	}
}
