package justfatlard.copper_golem_workers;

import java.util.Collection;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * How alike two items are, for an item with no chest of its own: it goes to the chest whose items
 * are most like it.
 *
 * <p>Two tiers. <b>Family</b> is the same thing in another variant: oak and spruce planks, red and
 * blue wool, andesite and polished andesite. Found by a narrow tag they share (a tag with few
 * members says much more than {@code mineable/pickaxe} with thousands), or by their names, once the
 * words that only make a variant are taken off. <b>Category</b> is near each other in the creative
 * menu, within one tab: the map every player already has in their head, which also files a modded
 * item wherever its own mod put it.
 */
public final class Likeness {
	private Likeness() {}

	public enum Tier { NONE, CATEGORY, FAMILY }

	/** A tag this small names a family; a bigger one names something too broad to sort by. */
	private static final int FAMILY_TAG_MOST = 48;
	/** How far apart in one creative tab still counts as one category: three rows of a chest. */
	private static final int CATEGORY_REACH = 27;

	/** Words that make a variant of a thing rather than another thing. */
	private static final Set<String> VARIANT_WORDS = Set.of(
		"polished", "smooth", "cut", "chiseled", "cracked", "mossy", "stripped", "waxed",
		"exposed", "weathered", "oxidized", "infested",
		"white", "orange", "magenta", "light", "blue", "yellow", "lime", "pink", "gray", "cyan",
		"purple", "brown", "green", "red", "black",
		"oak", "spruce", "birch", "jungle", "acacia", "dark", "mangrove", "cherry", "pale",
		"bamboo", "crimson", "warped",
		"slab", "stairs", "wall", "fence", "gate", "button", "pressure", "plate", "door", "trapdoor");

	private record Place(int tab, int index) {}

	private static volatile Map<Item, Place> places = Map.of();
	private static final Map<Item, Set<Object>> FAMILIES = new ConcurrentHashMap<>();

	/** Rebuilt when the server starts and when datapacks reload, since tags and tabs change then. */
	static void rebuild(MinecraftServer server) {
		FAMILIES.clear();
		try {
			CreativeModeTabs.tryRebuildTabContents(server.overworld().enabledFeatures(), true, server.registryAccess());
		} catch (RuntimeException e) {
			Main.LOGGER.warn("[{}] Could not read the creative tabs; items are alike by family only: {}", Main.MOD_ID, e.toString());
			places = Map.of();
			return;
		}
		Map<Item, Place> built = new IdentityHashMap<>();
		int tab = 0;
		for (CreativeModeTab category : CreativeModeTabs.allTabs()) {
			if (category.getType() != CreativeModeTab.Type.CATEGORY) continue;
			int index = 0;
			for (ItemStack stack : category.getDisplayItems()) built.putIfAbsent(stack.getItem(), new Place(tab, index++));
			tab++;
		}
		places = built;
	}

	/** How alike {@code item} is to the closest of {@code others}, and how close within that tier. */
	public record Match(Tier tier, int strength) implements Comparable<Match> {
		static final Match NONE = new Match(Tier.NONE, 0);

		@Override
		public int compareTo(Match other) {
			int byTier = this.tier.compareTo(other.tier);
			return byTier != 0 ? byTier : Integer.compare(this.strength, other.strength);
		}
	}

	/**
	 * The best match of {@code item} among {@code others}. For a family, strength is how many of
	 * the others are family: the chest with most of them wins. For a category, it is how close the
	 * nearest one sits, so nearer is stronger.
	 */
	public static Match of(Item item, Collection<Item> others) {
		Set<Object> family = familyOf(item);
		int kin = 0;
		for (Item other : others) {
			if (other != item && !java.util.Collections.disjoint(family, familyOf(other))) kin++;
		}
		if (kin > 0) return new Match(Tier.FAMILY, kin);

		Place place = places.get(item);
		if (place == null) return Match.NONE;
		int nearest = Integer.MAX_VALUE;
		for (Item other : others) {
			Place there = places.get(other);
			if (there != null && there.tab == place.tab) nearest = Math.min(nearest, Math.abs(there.index - place.index));
		}
		return nearest <= CATEGORY_REACH ? new Match(Tier.CATEGORY, CATEGORY_REACH - nearest) : Match.NONE;
	}

	/** The narrow tags an item is in, and its name without its variant words: what it shares with kin. */
	private static Set<Object> familyOf(Item item) {
		return FAMILIES.computeIfAbsent(item, it -> {
			Set<Object> keys = new HashSet<>();
			it.builtInRegistryHolder().tags().forEach(tag -> {
				if (BuiltInRegistries.ITEM.get(tag).map(set -> set.size() <= FAMILY_TAG_MOST).orElse(false)) keys.add(tag);
			});
			String stem = stem(BuiltInRegistries.ITEM.getKey(it).getPath());
			if (!stem.isEmpty()) keys.add(stem);
			return Set.copyOf(keys);
		});
	}

	static String stem(String path) {
		StringBuilder kept = new StringBuilder();
		for (String word : path.split("_")) {
			if (VARIANT_WORDS.contains(word)) continue;
			if (!kept.isEmpty()) kept.append('_');
			kept.append(word);
		}
		return kept.toString();
	}
}
