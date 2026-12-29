package justfatlard.copper_golem_workers;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.Permissions;
import net.minecraft.world.entity.animal.golem.CopperGolem;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.AABB;
import org.jspecify.annotations.Nullable;

/**
 * Chests and areas sorting golems are told to leave alone, kept with the dimension they are in.
 * {@link Sorting} asks here of every container and item it looks at; a program's own take and put do not.
 */
public final class LeftAlone {
	private LeftAlone() {}

	/** Every block from {@code from} to {@code to}, both in it. A chest's is the block it stands on, or the two of a double one. */
	public record Entry(UUID id, UUID maker, String makerName, boolean chest, BlockPos from, BlockPos to) {
		static final Codec<Entry> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			UUIDUtil.CODEC.fieldOf("id").forGetter(Entry::id),
			UUIDUtil.CODEC.fieldOf("maker").forGetter(Entry::maker),
			Codec.STRING.fieldOf("maker_name").forGetter(Entry::makerName),
			Codec.BOOL.fieldOf("chest").forGetter(Entry::chest),
			BlockPos.CODEC.fieldOf("from").forGetter(Entry::from),
			BlockPos.CODEC.fieldOf("to").forGetter(Entry::to)
		).apply(instance, Entry::new));

		static Entry between(ServerPlayer maker, boolean chest, BlockPos one, BlockPos other) {
			return new Entry(UUID.randomUUID(), maker.getUUID(), maker.getGameProfile().name(), chest, BlockPos.min(one, other), BlockPos.max(one, other));
		}

		public boolean holds(BlockPos pos) {
			return pos.getX() >= this.from.getX() && pos.getX() <= this.to.getX()
				&& pos.getY() >= this.from.getY() && pos.getY() <= this.to.getY()
				&& pos.getZ() >= this.from.getZ() && pos.getZ() <= this.to.getZ();
		}

		AABB box() {
			return AABB.encapsulatingFullBlocks(this.from, this.to);
		}

		String size() {
			return LeftAlone.size(this.from, this.to);
		}
	}

	public static final AttachmentType<List<Entry>> LEFT_ALONE = AttachmentRegistry.create(Main.id("left_alone"),
		builder -> builder.persistent(Entry.CODEC.listOf()));

	/** How many each player may have in a dimension. */
	static final int MOST_EACH = 64;
	/** The longest side of an area. */
	static final int MOST_ACROSS = 128;

	/** Whose golems an entry holds for: everybody's. */
	static boolean appliesTo(Entry entry, CopperGolem golem) {
		return true;
	}

	/** Who may take an entry off the list: whoever made it, or an operator. */
	static boolean mayRemove(ServerPlayer player, Entry entry) {
		return entry.maker().equals(player.getUUID()) || player.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER);
	}

	public static List<Entry> all(ServerLevel level) {
		List<Entry> all = level.getAttached(LEFT_ALONE);
		return all == null ? List.of() : all;
	}

	/** What holds for {@code golem}, nearest it first. */
	static List<Entry> of(ServerLevel level, CopperGolem golem) {
		return all(level).stream().filter(entry -> appliesTo(entry, golem))
			.sorted(java.util.Comparator.comparingDouble(entry -> entry.box().distanceToSqr(golem.position()))).toList();
	}

	public static boolean covers(ServerLevel level, CopperGolem golem, BlockPos pos) {
		for (Entry entry : all(level)) if (entry.holds(pos) && appliesTo(entry, golem)) return true;
		return false;
	}

	/** Whether the container at {@code pos} is left alone: a double chest is, whichever half of it an entry holds. */
	public static boolean covers(ServerLevel level, CopperGolem golem, BlockPos pos, BlockState state) {
		if (all(level).isEmpty()) return false;
		return covers(level, golem, pos) || covers(level, golem, Sorting.otherHalf(pos, state));
	}

	/** Adds {@code entry}; why not, when it cannot be. */
	static @Nullable String add(ServerLevel level, Entry entry) {
		List<Entry> all = new ArrayList<>(all(level));
		if (all.stream().anyMatch(other -> other.maker().equals(entry.maker()) && other.holds(entry.from()) && other.holds(entry.to()))) return "Already left alone";
		if (all.stream().filter(other -> other.maker().equals(entry.maker())).count() >= MOST_EACH) return "Your list is full: remove something first";
		all.add(entry);
		level.setAttached(LEFT_ALONE, List.copyOf(all));
		return null;
	}

	static @Nullable Entry find(ServerLevel level, UUID id) {
		for (Entry entry : all(level)) if (entry.id().equals(id)) return entry;
		return null;
	}

	static void remove(ServerLevel level, UUID id) {
		List<Entry> all = new ArrayList<>(all(level));
		if (all.removeIf(entry -> entry.id().equals(id))) level.setAttached(LEFT_ALONE, List.copyOf(all));
	}

	/** Whether a sorting golem has any business with this block. */
	static boolean isSorted(BlockState state) {
		return state.is(Main.DESTINATIONS) || state.is(Main.SOURCES) || state.is(IceBoxes.BLOCKS);
	}

	/** How many containers a golem would sort stand in an area, a double chest being one, as far as it is loaded. */
	static int containersIn(ServerLevel level, Entry area) {
		Set<BlockPos> found = new HashSet<>();
		for (int x = area.from().getX() >> 4; x <= area.to().getX() >> 4; x++) {
			for (int z = area.from().getZ() >> 4; z <= area.to().getZ() >> 4; z++) {
				LevelChunk chunk = level.getChunkSource().getChunkNow(x, z);
				if (chunk == null) continue;
				for (BlockEntity there : chunk.getBlockEntities().values()) {
					BlockPos pos = there.getBlockPos();
					if (isSorted(there.getBlockState()) && area.holds(pos)) found.add(Sorting.keyOf(pos, there.getBlockState()));
				}
			}
		}
		return found.size();
	}

	static String size(BlockPos one, BlockPos other) {
		return (Math.abs(one.getX() - other.getX()) + 1) + " x " + (Math.abs(one.getZ() - other.getZ()) + 1) + ", "
			+ (Math.abs(one.getY() - other.getY()) + 1) + " high";
	}

	/** An entry in the list: what, where, and how far from the golem. */
	static String describe(ServerLevel level, Entry entry, CopperGolem golem) {
		String what = "Area " + entry.size();
		if (entry.chest()) {
			BlockState state = level.hasChunkAt(entry.from()) ? level.getBlockState(entry.from()) : null;
			if (state != null && !isSorted(state)) state = level.getBlockState(entry.to());
			what = state == null ? "Chest" : isSorted(state) ? state.getBlock().getName().getString() : "A chest, gone now,";
		}
		int off = (int) Math.round(Math.sqrt(entry.box().distanceToSqr(golem.position())));
		return what + " at " + entry.from().getX() + " " + entry.from().getY() + " " + entry.from().getZ()
			+ (off == 0 ? ", right here" : off == 1 ? ", 1 block off" : ", " + off + " blocks off");
	}
}
