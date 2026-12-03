package justfatlard.copper_golem_workers;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import justfatlard.pandorical.api.PandoricalApi;
import justfatlard.pandorical.api.SettingsApi;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.core.UUIDUtil;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.DyeColor;
import org.jspecify.annotations.Nullable;

/**
 * A player's programs: theirs to give any golem they own, kept on the player so they follow them
 * from golem to golem and world to world. Sort comes first, built in: it can be read and copied like
 * any other, never changed or deleted, and it is what a golem does until it is given another.
 */
public final class Library {
	private Library() {}

	/** One program: its name, the colour its golems wear on the rod's knob, and its text. */
	public record Saved(UUID id, String name, @Nullable DyeColor colour, String text) {
		public static final Codec<Saved> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			UUIDUtil.CODEC.fieldOf("id").forGetter(Saved::id),
			Codec.STRING.fieldOf("name").forGetter(Saved::name),
			DyeColor.CODEC.optionalFieldOf("colour").forGetter(saved -> java.util.Optional.ofNullable(saved.colour())),
			Codec.STRING.fieldOf("text").forGetter(Saved::text)
		).apply(instance, (id, name, colour, text) -> new Saved(id, name, colour.orElse(null), text)));

		public boolean isSort() {
			return SORT_ID.equals(this.id);
		}
	}

	public static final UUID SORT_ID = new UUID(0L, 0L);

	/**
	 * Sort, written as the steps it amounts to, so that reading it teaches the language and a copy
	 * is a sorter to change. The golem running it uses the full sorter, which remembers what it saw
	 * and finds homes for things beside their kind; a copy runs the two steps.
	 */
	public static final Saved SORT = new Saved(SORT_ID, "Sort", null,
		"take any from nearest #" + Main.MOD_ID + ":sources\nsort\n");

	public static final AttachmentType<List<Saved>> LIBRARY = AttachmentRegistry.create(Main.id("library"),
		builder -> builder.persistent(Saved.CODEC.listOf()).copyOnDeath());

	public static final int MOST_FALLBACK = 16;
	private static SettingsApi.@Nullable Setting<Integer> most;

	static void register() {
		most = PandoricalApi.settings().serverGroup(Main.MOD_ID, "Copper Golem Workers")
			.number("programs", "Programs each player may keep", 1, 32, 1, MOST_FALLBACK)
			.describe("Sort, built in, is not counted");
	}

	/** How many programs of their own a player may keep, Sort aside. */
	public static int most(MinecraftServer server) {
		return most == null ? MOST_FALLBACK : most.get(server);
	}

	/** Sets the limit, as the settings screen would, {@code player} being the operator who sets it. */
	public static void setMost(ServerPlayer player, int value) {
		if (most != null) most.set(player, value);
	}

	/** The player's own programs, Sort not among them. */
	public static List<Saved> own(ServerPlayer player) {
		List<Saved> saved = player.getAttached(LIBRARY);
		return saved == null ? List.of() : saved;
	}

	/** Sort, then the player's own. */
	public static List<Saved> all(ServerPlayer player) {
		List<Saved> all = new ArrayList<>();
		all.add(SORT);
		all.addAll(own(player));
		return all;
	}

	public static @Nullable Saved find(ServerPlayer player, UUID id) {
		for (Saved saved : all(player)) {
			if (saved.id().equals(id)) return saved;
		}
		return null;
	}

	/** Whether the player has room for another of their own. */
	public static boolean hasRoom(ServerPlayer player) {
		return own(player).size() < most(player.level().getServer());
	}

	/**
	 * Puts {@code saved} in the library, replacing the program of its id or adding it. False, and
	 * nothing kept, for Sort, or for a new one with no room.
	 */
	public static boolean put(ServerPlayer player, Saved saved) {
		if (saved.isSort()) return false;
		List<Saved> list = new ArrayList<>(own(player));
		for (int i = 0; i < list.size(); i++) {
			if (list.get(i).id().equals(saved.id())) {
				list.set(i, saved);
				player.setAttached(LIBRARY, List.copyOf(list));
				return true;
			}
		}
		if (!hasRoom(player)) return false;
		list.add(saved);
		player.setAttached(LIBRARY, List.copyOf(list));
		return true;
	}

	public static void delete(ServerPlayer player, UUID id) {
		List<Saved> list = new ArrayList<>(own(player));
		if (list.removeIf(saved -> saved.id().equals(id))) player.setAttached(LIBRARY, List.copyOf(list));
	}

	/**
	 * A new program of {@code text}, kept in the library when there is room. Without room it is
	 * still returned, for a golem to run, and {@code kept} says so.
	 */
	public static Saved keep(ServerPlayer player, String name, String text, boolean[] kept) {
		Saved saved = new Saved(UUID.randomUUID(), freeName(player, name), nextColour(player), text);
		kept[0] = put(player, saved);
		return saved;
	}

	/** {@code name}, or {@code name 2}, {@code name 3}... whichever the player has not used. */
	public static String freeName(ServerPlayer player, String name) {
		List<String> used = all(player).stream().map(Saved::name).toList();
		if (!used.contains(name)) return name;
		for (int n = 2; ; n++) {
			if (!used.contains(name + " " + n)) return name + " " + n;
		}
	}

	/** The first colour none of the player's programs wears, so a new one stands out from the rest. */
	public static DyeColor nextColour(ServerPlayer player) {
		List<DyeColor> used = own(player).stream().map(Saved::colour).toList();
		for (DyeColor colour : DyeColor.values()) {
			if (!used.contains(colour)) return colour;
		}
		return DyeColor.values()[own(player).size() % DyeColor.values().length];
	}
}
