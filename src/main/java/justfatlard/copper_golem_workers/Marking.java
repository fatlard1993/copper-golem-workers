package justfatlard.copper_golem_workers;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBundlePacket;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.animal.golem.CopperGolem;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Pointing at what golems should {@link LeftAlone leave alone}: a click on a chest, or on two opposite corners
 * of an area. What is left alone is outlined meanwhile, and while the program screen lists it, in dust only
 * the player it is for is sent.
 */
final class Marking {
	private Marking() {}

	private static final int GIVE_UP = 60 * 20;
	/** The sneak that opened the golem's programs may still be held. */
	private static final int SNEAK_GRACE = 20;
	/** One click can arrive once for each hand, and a held button every four ticks: these are one click. */
	private static final int SAME_CLICK = 6;
	private static final int DRAW_EVERY = 10;
	private static final int NOTE_TICKS = 40;
	private static final double DRAWN_WITHIN = 48;
	private static final int MOST_DRAWN = 8;
	private static final double STEP = 0.3;
	private static final int MOST_PER_EDGE = 24;
	private static final int COPPER = 0xE0784F, WHITE = 0xFFFFFF;

	private static final class Mark {
		final ServerLevel level;
		final CopperGolem golem;
		final boolean area;
		final BiConsumer<ServerPlayer, String> done;
		final int started;
		int until;
		@Nullable BlockPos corner;
		String note = "";
		int noteUntil;

		Mark(ServerLevel level, CopperGolem golem, boolean area, BiConsumer<ServerPlayer, String> done, int now) {
			this.level = level;
			this.golem = golem;
			this.area = area;
			this.done = done;
			this.started = now;
			this.until = now + GIVE_UP;
		}
	}

	private static final Map<UUID, Mark> MARKING = new ConcurrentHashMap<>();
	/** Until when a player's clicks are still the one that marked something, and do nothing more. */
	private static final Map<UUID, Integer> SPENT = new ConcurrentHashMap<>();

	static void register() {
		UseBlockCallback.EVENT.register((player, level, hand, hit) ->
			player instanceof ServerPlayer server ? clicked(server, hit.getBlockPos()) : InteractionResult.PASS);
		AttackBlockCallback.EVENT.register((player, level, hand, pos, direction) ->
			player instanceof ServerPlayer server ? clicked(server, pos) : InteractionResult.PASS);
		ServerTickEvents.END_SERVER_TICK.register(Marking::tick);
		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
			MARKING.remove(handler.getPlayer().getUUID());
			SPENT.remove(handler.getPlayer().getUUID());
		});
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
			MARKING.clear();
			SPENT.clear();
		});
	}

	static boolean marking(ServerPlayer player) {
		return MARKING.containsKey(player.getUUID());
	}

	/** {@code done} is told how it went, marked or not. */
	static void start(ServerPlayer player, CopperGolem golem, boolean area, BiConsumer<ServerPlayer, String> done) {
		Mark mark = new Mark(player.level(), golem, area, done, player.level().getServer().getTickCount());
		MARKING.put(player.getUUID(), mark);
		player.sendOverlayMessage(Component.literal(prompt(player, mark, mark.started)));
	}

	private static InteractionResult clicked(ServerPlayer player, BlockPos pos) {
		int now = player.level().getServer().getTickCount();
		Integer spent = SPENT.get(player.getUUID());
		Mark mark = MARKING.get(player.getUUID());
		if (mark == null && (spent == null || now >= spent)) return InteractionResult.PASS;
		SPENT.put(player.getUUID(), now + SAME_CLICK);
		if (mark == null || spent != null && now < spent) return InteractionResult.SUCCESS;
		if (player.level() != mark.level) return InteractionResult.SUCCESS;

		if (!mark.area) {
			BlockState state = mark.level.getBlockState(pos);
			if (LeftAlone.isSorted(state)) add(player, mark, LeftAlone.Entry.between(player, true, pos, Sorting.otherHalf(pos, state)));
			else note(player, mark, "Golems never sort that. Right-click a chest, or sneak to cancel", now);
		} else if (mark.corner == null) {
			mark.corner = pos.immutable();
			mark.until = now + GIVE_UP;
			player.sendOverlayMessage(Component.literal(prompt(player, mark, now)));
		} else if (tooBig(mark.corner, pos)) {
			note(player, mark, "Too big: " + LeftAlone.MOST_ACROSS + " blocks each way at most", now);
		} else {
			add(player, mark, LeftAlone.Entry.between(player, false, mark.corner, pos));
		}
		return InteractionResult.SUCCESS;
	}

	private static void add(ServerPlayer player, Mark mark, LeftAlone.Entry entry) {
		String why = LeftAlone.add(mark.level, entry);
		if (why != null) {
			finish(player, mark, why);
			return;
		}
		if (entry.chest()) {
			finish(player, mark, "Golems leave that chest alone now");
			return;
		}
		int chests = LeftAlone.containersIn(mark.level, entry);
		finish(player, mark, "Left alone: " + entry.size() + ", with " + (chests == 0 ? "no chest" : chests == 1 ? "1 chest" : chests + " chests") + " in it");
	}

	private static void finish(ServerPlayer player, Mark mark, String said) {
		MARKING.remove(player.getUUID());
		player.sendOverlayMessage(Component.empty());
		mark.done.accept(player, said);
	}

	private static boolean tooBig(BlockPos one, BlockPos other) {
		return Math.max(Math.max(Math.abs(one.getX() - other.getX()), Math.abs(one.getY() - other.getY())), Math.abs(one.getZ() - other.getZ())) >= LeftAlone.MOST_ACROSS;
	}

	private static void note(ServerPlayer player, Mark mark, String note, int now) {
		mark.note = note;
		mark.noteUntil = now + NOTE_TICKS;
		player.sendOverlayMessage(Component.literal(note));
	}

	private static String prompt(ServerPlayer player, Mark mark, int now) {
		if (now < mark.noteUntil) return mark.note;
		if (!mark.area) return "Right-click the chest to leave alone. Sneak to cancel";
		if (mark.corner == null) return "Right-click a bottom corner of the area. Sneak to cancel";
		BlockPos at = lookedAt(player);
		return "Now the opposite corner, at the top" + (at == null ? "" : ": " + LeftAlone.size(mark.corner, at)) + ". Sneak to cancel";
	}

	private static @Nullable BlockPos lookedAt(ServerPlayer player) {
		HitResult hit = player.pick(player.blockInteractionRange(), 1F, false);
		return hit instanceof BlockHitResult block && hit.getType() == HitResult.Type.BLOCK ? block.getBlockPos() : null;
	}

	private static void tick(MinecraftServer server) {
		int now = server.getTickCount();
		SPENT.values().removeIf(until -> now >= until);
		for (Map.Entry<UUID, Mark> entry : MARKING.entrySet()) {
			Mark mark = entry.getValue();
			ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
			if (player == null) MARKING.remove(entry.getKey());
			else if (player.level() != mark.level) finish(player, mark, "You left: nothing was added");
			else if (player.isShiftKeyDown() && now > mark.started + SNEAK_GRACE) finish(player, mark, "Cancelled: nothing was added");
			else if (now > mark.until) finish(player, mark, "Pointing ran out: nothing was added");
		}
		if (now % DRAW_EVERY != 0) return;
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			Mark mark = MARKING.get(player.getUUID());
			CopperGolem golem = mark != null ? mark.golem : ProgramScreen.listingLeftAlone(player);
			if (golem == null) continue;
			List<Packet<? super ClientGamePacketListener>> motes = new ArrayList<>();
			LeftAlone.of(player.level(), golem).stream().map(LeftAlone.Entry::box)
				.filter(box -> box.distanceToSqr(player.position()) < DRAWN_WITHIN * DRAWN_WITHIN)
				.sorted(java.util.Comparator.comparingDouble(box -> box.distanceToSqr(player.position())))
				.limit(MOST_DRAWN).forEach(box -> outline(motes, box, COPPER));
			if (mark != null) {
				player.sendOverlayMessage(Component.literal(prompt(player, mark, now)));
				if (mark.corner != null) {
					BlockPos at = lookedAt(player);
					outline(motes, AABB.encapsulatingFullBlocks(mark.corner, at == null || tooBig(mark.corner, at) ? mark.corner : at), WHITE);
				}
			}
			if (!motes.isEmpty()) player.connection.send(new ClientboundBundlePacket(motes));
		}
	}

	private static void outline(List<Packet<? super ClientGamePacketListener>> motes, AABB around, int colour) {
		DustParticleOptions mote = new DustParticleOptions(colour, 0.7F);
		AABB box = around.inflate(0.02);
		double[] xs = {box.minX, box.maxX}, ys = {box.minY, box.maxY}, zs = {box.minZ, box.maxZ};
		for (double y : ys) for (double z : zs) edge(motes, mote, new Vec3(box.minX, y, z), new Vec3(box.maxX, y, z));
		for (double x : xs) for (double z : zs) edge(motes, mote, new Vec3(x, box.minY, z), new Vec3(x, box.maxY, z));
		for (double x : xs) for (double y : ys) edge(motes, mote, new Vec3(x, y, box.minZ), new Vec3(x, y, box.maxZ));
	}

	private static void edge(List<Packet<? super ClientGamePacketListener>> motes, DustParticleOptions mote, Vec3 from, Vec3 to) {
		int count = (int) Math.clamp(Math.ceil(from.distanceTo(to) / STEP), 2, MOST_PER_EDGE);
		for (int i = 0; i <= count; i++) {
			Vec3 at = from.lerp(to, i / (double) count);
			motes.add(new ClientboundLevelParticlesPacket(mote, true, false, at.x, at.y, at.z, 0, 0, 0, 0, 1));
		}
	}
}
