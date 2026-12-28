package justfatlard.copper_golem_workers;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.animal.golem.CopperGolem;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * What a block pointed at can be written as in a step, the ways that work anywhere first: the nearest of
 * its kind, home, and last the exact spot. Each says whether it would find that same block from where the
 * golem stands now, looked for as its program looks: the nearest it can get to.
 */
final class Capture {
	private Capture() {}

	/** As far as a program looks for the nearest of anything. */
	private static final int ACROSS = 16;
	private static final int UP = 8;
	private static final int MOST_KINDS = 2;

	/** @param finds whether this finds the block that was pointed at */
	record Choice(String label, String text, String tip, boolean finds) {}

	/** Kinds worth asking for, by the tag that holds them, the narrower first where one is inside another. */
	private static final Map<String, String> KINDS = new LinkedHashMap<>();
	static {
		KINDS.put("copper_chests", "copper chest");
		KINDS.put("shulker_boxes", "shulker box");
		KINDS.put("logs", "log");
		KINDS.put("leaves", "leaves");
		KINDS.put("saplings", "sapling");
		KINDS.put("small_flowers", "small flower");
		KINDS.put("flowers", "flower");
		KINDS.put("crops", "crop");
		KINDS.put("buttons", "button");
		KINDS.put("pressure_plates", "pressure plate");
		KINDS.put("wooden_doors", "wooden door");
		KINDS.put("doors", "door");
		KINDS.put("fence_gates", "fence gate");
		KINDS.put("wooden_trapdoors", "wooden trapdoor");
		KINDS.put("trapdoors", "trapdoor");
		KINDS.put("beds", "bed");
		KINDS.put("beehives", "hive or nest");
		KINDS.put("campfires", "campfire");
		KINDS.put("cauldrons", "cauldron");
		KINDS.put("anvil", "anvil");
		KINDS.put("candles", "candle");
		KINDS.put("signs", "sign");
		KINDS.put("rails", "rail");
		KINDS.put("wool", "wool");
		KINDS.put("planks", "planks");
		KINDS.put("coal_ores", "coal ore");
		KINDS.put("copper_ores", "copper ore");
		KINDS.put("iron_ores", "iron ore");
		KINDS.put("gold_ores", "gold ore");
		KINDS.put("redstone_ores", "redstone ore");
		KINDS.put("lapis_ores", "lapis ore");
		KINDS.put("diamond_ores", "diamond ore");
		KINDS.put("emerald_ores", "emerald ore");
		KINDS.put("sand", "sand");
		KINDS.put("dirt", "dirt");
	}

	/** Every way to write this block, for a step of this verb. */
	static List<Choice> of(ServerLevel level, @Nullable CopperGolem golem, String verb, BlockPos pos) {
		List<Choice> choices = new ArrayList<>();
		BlockState state = level.getBlockState(pos);
		// A block goes where there is none yet, which nearest has no word for.
		if (!verb.equals("place") && !state.isAir()) {
			boolean walks = !verb.equals("when") && !verb.equals("while") && !verb.equals("look");
			String id = shown(BuiltInRegistries.BLOCK.getKey(state.getBlock()));
			String name = id.substring(id.indexOf(':') + 1).replace('_', ' ');
			boolean crop = crop(state);
			if (crop) {
				choices.add(nearest(level, golem, pos, walks, "nearest grown " + id, "The nearest " + name + " that is ready to pick",
					there -> there.is(state.getBlock()) && ripe(there)));
			}
			choices.add(nearest(level, golem, pos, walks, "nearest " + id, "The nearest " + name + ", wherever the golem is", there -> there.is(state.getBlock())));
			int kinds = 0;
			for (Map.Entry<String, String> kind : KINDS.entrySet()) {
				TagKey<Block> tag = TagKey.create(Registries.BLOCK, Identifier.withDefaultNamespace(kind.getKey()));
				if (kinds == MOST_KINDS || !state.is(tag)) continue;
				kinds++;
				Choice any = nearest(level, golem, pos, walks, "nearest " + (crop ? "grown " : "") + "#" + kind.getKey(),
					"The nearest " + kind.getValue() + " of any sort" + (crop ? " that is ready to pick" : ""), there -> there.is(tag) && (!crop || ripe(there)));
				choices.add(new Choice("any " + kind.getValue(), any.text(), any.tip(), any.finds()));
			}
		}
		Programs.Assignment running = golem == null ? null : Programs.of(golem);
		if (running != null && (pos.equals(running.home()) || verb.equals("walk") && pos.equals(running.home().below()))) {
			choices.add(new Choice("home", "home", "Where the golem was given its program", true));
		}
		String spot = pos.getX() + " " + pos.getY() + " " + pos.getZ();
		choices.add(new Choice("this exact spot", spot, "Only ever " + spot + ", even if the golem is taken somewhere else", true));
		return choices;
	}

	/** What goes in the box until another is chosen: the first that finds the block that was pointed at. */
	static Choice first(List<Choice> choices) {
		return choices.stream().filter(Choice::finds).findFirst().orElse(choices.getLast());
	}

	private static Choice nearest(ServerLevel level, @Nullable CopperGolem golem, BlockPos pos, boolean walks, String text, String means, Predicate<BlockState> matches) {
		BlockPos found = golem == null || golem.level() != level ? null : find(level, golem, walks, matches);
		boolean same = pos.equals(found);
		String now = same ? ". From here that is the one you clicked" : found == null ? ". The golem finds none it can get to from here"
			: ". From here that is another one, at " + found.getX() + " " + found.getY() + " " + found.getZ();
		return new Choice(text, text, means + now, same);
	}

	private static @Nullable BlockPos find(ServerLevel level, CopperGolem golem, boolean walks, Predicate<BlockState> matches) {
		BlockPos center = golem.blockPosition();
		List<BlockPos> found = new ArrayList<>();
		for (BlockPos at : BlockPos.betweenClosed(center.offset(-ACROSS, -UP, -ACROSS), center.offset(ACROSS, UP, ACROSS))) {
			if (matches.test(level.getBlockState(at))) found.add(at.immutable());
		}
		found.sort(java.util.Comparator.comparingDouble(at -> at.distSqr(center)));
		return found.stream().limit(walks ? 12 : 1).filter(at -> !walks || reaches(level, golem, at)).findFirst().orElse(null);
	}

	private static boolean reaches(ServerLevel level, CopperGolem golem, BlockPos at) {
		BlockState state = level.getBlockState(at);
		AABB box = golem.getBoundingBox();
		if (Hands.inReach(level, at, state, box)) return true;
		BlockPos end = Hands.pathEnd(golem, at);
		return end != null && Hands.inReach(level, at, state, box.move(Vec3.atBottomCenterOf(end).subtract(golem.position())));
	}

	private static boolean crop(BlockState state) {
		return state.getBlock() instanceof CropBlock || state.is(Blocks.NETHER_WART) || state.is(Blocks.SWEET_BERRY_BUSH) || state.is(Blocks.COCOA);
	}

	private static boolean ripe(BlockState state) {
		if (state.getBlock() instanceof CropBlock crop) return crop.isMaxAge(state);
		if (state.hasProperty(BlockStateProperties.AGE_3)) return state.getValue(BlockStateProperties.AGE_3) == 3;
		return state.hasProperty(BlockStateProperties.AGE_2) && state.getValue(BlockStateProperties.AGE_2) == 2;
	}

	private static String shown(Identifier id) {
		return id.getNamespace().equals("minecraft") ? id.getPath() : id.toString();
	}
}
