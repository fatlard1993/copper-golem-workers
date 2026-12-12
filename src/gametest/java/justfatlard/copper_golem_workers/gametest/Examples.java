package justfatlard.copper_golem_workers.gametest;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import justfatlard.copper_golem_workers.Owners;
import justfatlard.copper_golem_workers.Programs;
import justfatlard.pandorical.program.Program;
import justfatlard.pandorical.gametest.Smoke;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.Container;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.golem.CopperGolem;
import net.minecraft.world.entity.animal.sheep.Sheep;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.SlabType;

import static justfatlard.copper_golem_workers.gametest.Kit.check;

/**
 * The README's example programs, each run from the very file the README shows, in a yard built as its
 * notes say to build one: each does its job, and then idles with no step failing, since a farm that
 * stumbles every time there is nothing to do is not one that works.
 */
public final class Examples implements FabricClientGameTest {

	@Override
	public void runTest(ClientGameTestContext context) {
		Smoke.run(context, Kit.MOD_ID, session -> {
			Kit.prepare(session);
			Kit.command(session, "weather clear");
			Scenes scenes = Kit.ask(session, server -> build(server.overworld(), session));

			// The tree, the sheep and the floor, all at once.
			int farmed = Kit.waitFor(session, 3600, () -> Kit.ask(session, server -> {
				ServerLevel level = server.overworld();
				return level.getBlockState(scenes.dirt.above()).is(Blocks.OAK_SAPLING)
					&& Kit.count(Kit.containerAt(level, scenes.logChest), Items.OAK_SAPLING) == 2
					&& Kit.containerAt(level, scenes.axeBarrel).getItem(0).is(Items.IRON_AXE)
					&& wool(Kit.containerAt(level, scenes.woolChest)) > 0
					&& Kit.containerAt(level, scenes.shearsBarrel).getItem(0).is(Items.SHEARS)
					&& Kit.count(Kit.containerAt(level, scenes.floorChest), Items.COBBLESTONE) == 5
					&& Kit.count(Kit.containerAt(level, scenes.floorChest), Items.STICK) == 3
					&& Kit.count(Kit.containerAt(level, scenes.wheatChest), Items.WHEAT) == 2
					&& scenes.ripe.stream().allMatch(crop -> level.getBlockState(crop).is(Blocks.WHEAT)
						&& ((CropBlock) Blocks.WHEAT).getAge(level.getBlockState(crop)) < 7);
			}));
			check(farmed > 0, "the farms did not finish: " + report(session, scenes));
			Kit.ask(session, server -> {
				ServerLevel level = server.overworld();
				check(level.getBlockState(scenes.dirt.above(2)).isAir() && level.getBlockState(scenes.dirt.above(3)).isAir(), "the trunk still stands");
				check(Kit.count(Kit.containerAt(level, scenes.logChest), Items.OAK_LOG) == 2, "the logs are not in the chest: " + report(session, scenes));
				check(Kit.containerAt(level, scenes.axeBarrel).getItem(0).getDamageValue() == 2, "the axe was not worn by the two logs it cut");
				check(Kit.containerAt(level, scenes.shearsBarrel).getItem(0).getDamageValue() >= 1, "the shears were not worn by shearing");
				List<BlockPos> cut = scenes.young.stream().filter(crop -> !level.getBlockState(crop).is(Blocks.WHEAT)).toList();
				check(cut.isEmpty(), "the wheat farm cut young wheat at " + cut);
				return null;
			});
			Kit.said("the tree farm cut, stored and replanted; the shearer sheared and stored the wool; the sweeper cleared the floor; the wheat farm cut and replanted only the grown wheat; in " + farmed + " ticks");

			// Chest to chest: one stack for each time the lever goes on. After the farms: a when starts on the lever
			// going on, and a golem new to the world rests a few seconds before it first works, so this one has long seen
			// the lever off, as a golem has that a player flips a lever for.
			flip(session, scenes.lever, true);
			int moved = Kit.waitFor(session, 1200, () -> Kit.ask(session, server ->
				total(Kit.containerAt(server.overworld(), scenes.toChest)) == 16));
			check(moved > 0, "the lever going on moved no stack: " + report(session, scenes));
			session.waitTicks(100);
			Kit.ask(session, server -> {
				check(total(Kit.containerAt(server.overworld(), scenes.toChest)) == 16, "one lever moved more than one stack");
				return null;
			});
			flip(session, scenes.lever, false);
			session.waitTicks(20);
			flip(session, scenes.lever, true);
			int again = Kit.waitFor(session, 1200, () -> Kit.ask(session, server ->
				total(Kit.containerAt(server.overworld(), scenes.toChest)) == 32));
			check(again > 0, "the lever going on again moved no second stack: " + report(session, scenes));
			Kit.said("chest to chest moved a stack each time the lever went on");

			// The fenced store: a stack out each time the lever goes on, the gate shut again after; with the barrel empty,
			// the gate opened and shut with nothing to fetch.
			for (int pulse = 1; pulse <= 3; pulse++) {
				int want = Math.min(pulse, 2) * 16;
				flip(session, scenes.storeLever, true);
				int fetched = Kit.waitFor(session, 1200, () -> Kit.ask(session, server ->
					total(Kit.containerAt(server.overworld(), scenes.storeChest)) == want
						&& !server.overworld().getBlockState(scenes.storeGate).getValue(FenceGateBlock.OPEN)
						&& Programs.lastFailure(scenes.golems.get("fenced-store")) == null));
				if (pulse == 3) session.waitTicks(300);
				int chest = Kit.ask(session, server -> total(Kit.containerAt(server.overworld(), scenes.storeChest)));
				boolean open = Kit.ask(session, server -> server.overworld().getBlockState(scenes.storeGate).getValue(FenceGateBlock.OPEN));
				check(fetched > 0 && chest == want && !open, "the fenced store's pulse " + pulse + " left the chest with " + chest + " of " + want
					+ ", gate open " + open + ": " + report(session, scenes));
				flip(session, scenes.storeLever, false);
				session.waitTicks(20);
			}
			Kit.said("the fenced store opened its gate, fetched a stack and shut it, twice, and then found the barrel empty");

			// The lamplighter, through a night and a day.
			Kit.command(session, "time set midnight");
			int lit = Kit.waitFor(session, 1200, () -> Kit.ask(session, server -> powered(server.overworld(), scenes.lamp)));
			check(lit > 0, "the lamplighter did not switch the lever on at night: " + report(session, scenes));
			Kit.command(session, "time set day");
			int out = Kit.waitFor(session, 1200, () -> Kit.ask(session, server -> !powered(server.overworld(), scenes.lamp)));
			check(out > 0, "the lamplighter did not switch the lever off by day: " + report(session, scenes));
			Kit.said("the lamplighter switched its lever on at night and off by day");

			// Idle, with nothing left to do: no step of any may fail.
			session.waitTicks(600);
			List<String> failed = Kit.ask(session, server -> {
				List<String> names = new ArrayList<>();
				scenes.golems.forEach((name, golem) -> {
					String failure = Programs.lastFailure(golem);
					if (failure != null) names.add(name + ": " + failure);
				});
				return names;
			});
			check(failed.isEmpty(), "examples failed a step: " + failed + report(session, scenes) + Kit.ask(session, server ->
				"\n  sheep " + server.overworld().getEntitiesOfClass(Sheep.class, new net.minecraft.world.phys.AABB(scenes.woolChest).inflate(12)).stream()
					.map(sheep -> sheep.position() + " sheared " + sheep.isSheared()).toList()));
			Kit.said("all seven examples idled without a step failing");
		});
		Kit.passed("Examples");
	}

	private record Scenes(Map<String, CopperGolem> golems, BlockPos lever, BlockPos toChest, BlockPos dirt, BlockPos axeBarrel,
		BlockPos logChest, BlockPos shearsBarrel, BlockPos woolChest, BlockPos floorChest, BlockPos lamp, BlockPos wheatChest, List<BlockPos> ripe,
		List<BlockPos> young, BlockPos storeLever, BlockPos storeChest, BlockPos storeGate, BlockPos storeBarrel) {}

	private static Scenes build(ServerLevel level, Smoke.Session session) {
		BlockPos origin = session.player().blockPosition();
		Map<String, CopperGolem> golems = new LinkedHashMap<>();

		BlockPos a = Kit.yard(level, origin.offset(40, 0, 0), 5, 3);
		BlockPos fromBarrel = a.offset(-3, 0, -2);
		barrel(level, fromBarrel, new ItemStack(Items.COBBLESTONE, 16), new ItemStack(Items.BRICK, 16));
		BlockPos toChest = a.offset(3, 0, -2);
		Kit.chest(level, toChest);
		BlockPos lever = a.offset(0, 0, -3);
		lever(level, lever);
		golems.put("chest-to-chest", golem(level, session, a.offset(0, 0, 1), "chest-to-chest"));

		// A trunk on dirt in a stone floor, as its notes say; saplings lying by it as leaves would drop them.
		BlockPos b = Kit.yard(level, origin.offset(-40, 0, 0), 6, 4);
		BlockPos dirt = b.offset(3, -1, 0);
		level.setBlockAndUpdate(dirt, Blocks.DIRT.defaultBlockState());
		level.setBlockAndUpdate(dirt.above(), Blocks.OAK_LOG.defaultBlockState());
		level.setBlockAndUpdate(dirt.above(2), Blocks.OAK_LOG.defaultBlockState());
		BlockPos axeBarrel = b.offset(-3, 0, -3);
		barrel(level, axeBarrel, new ItemStack(Items.IRON_AXE));
		BlockPos logChest = b.offset(-3, 0, 3);
		Kit.chest(level, logChest);
		for (int i = 0; i < 3; i++) {
			ItemEntity sapling = new ItemEntity(level, dirt.getX() - 0.5 + 0.3 * i, dirt.getY() + 1, dirt.getZ() + 1.5, new ItemStack(Items.OAK_SAPLING), 0, 0, 0);
			sapling.setNoPickUpDelay();
			sapling.setUnlimitedLifetime();
			level.addFreshEntity(sapling);
		}
		golems.put("tree-farm", golem(level, session, b, "tree-farm"));

		// A pen five blocks of grass across, the sheep off to one side of it.
		BlockPos c = Kit.yard(level, origin.offset(0, 0, 40), 6, 4);
		BlockPos pen = c.offset(3, 0, 0);
		for (int dx = -2; dx <= 2; dx++) {
			for (int dz = -2; dz <= 2; dz++) level.setBlockAndUpdate(pen.offset(dx, -1, dz), Blocks.GRASS_BLOCK.defaultBlockState());
		}
		BlockPos shearsBarrel = pen.offset(-3, 0, -2);
		barrel(level, shearsBarrel, new ItemStack(Items.SHEARS));
		BlockPos woolChest = pen.offset(-3, 0, 2);
		Kit.chest(level, woolChest);
		Sheep sheep = EntityTypes.SHEEP.create(level, EntitySpawnReason.COMMAND);
		sheep.snapTo(pen.getX() + 1.5, pen.getY(), pen.getZ() + 1.5, 0F, 0F);
		// Kept in its pen by having no speed, not by having no AI: a mob without AI is never pushed out of the way.
		sheep.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0);
		level.addFreshEntity(sheep);
		golems.put("sheep-shearer", golem(level, session, c.offset(-3, 0, 0), "sheep-shearer"));

		BlockPos d = Kit.yard(level, origin.offset(0, 0, -40), 5, 3);
		BlockPos floorChest = d.offset(0, 0, -2);
		Kit.chest(level, floorChest);
		drop(level, d.offset(1, 0, 0), new ItemStack(Items.COBBLESTONE, 5));
		drop(level, d.offset(-1, 0, -1), new ItemStack(Items.STICK, 3));
		golems.put("floor-sweeper", golem(level, session, d.offset(0, 0, 2), "floor-sweeper"));

		BlockPos e = Kit.yard(level, origin.offset(40, 0, -40), 5, 3);
		BlockPos lamp = e.offset(2, 0, -1);
		lever(level, lamp);
		golems.put("lamplighter", golem(level, session, e, "lamplighter"));

		// A field five across with its chest off to one side: two crops grown, one at the far corner, the rest young.
		// Watered, as a field is, from a slab-covered spring in its middle: dry farmland left bare turns back to dirt
		// at its next random tick, and a cut crop's farmland is bare from the cut, through the walk to the chest, until
		// the seed goes back in. Dry, about one run in ten lost a cut crop's farmland so, and the seed had nowhere to go.
		BlockPos f = Kit.yard(level, origin.offset(-40, 0, 40), 6, 4);
		BlockPos wheatChest = f.offset(-5, 0, -3);
		Kit.chest(level, wheatChest);
		BlockPos spring = f.offset(0, -1, 0);
		// Stone under it too, the yard floating as it does: a top slab's water runs out of its open lower half.
		level.setBlockAndUpdate(spring.below(), Blocks.STONE.defaultBlockState());
		level.setBlockAndUpdate(spring, Blocks.SMOOTH_STONE_SLAB.defaultBlockState()
			.setValue(SlabBlock.TYPE, SlabType.TOP).setValue(SlabBlock.WATERLOGGED, true));
		List<BlockPos> ripe = List.of(f.offset(2, 0, 2), f.offset(-1, 0, 0));
		List<BlockPos> young = new ArrayList<>();
		for (int dx = -2; dx <= 2; dx++) {
			for (int dz = -2; dz <= 2; dz++) {
				BlockPos crop = f.offset(dx, 0, dz);
				if (crop.below().equals(spring)) continue;
				level.setBlockAndUpdate(crop.below(), Blocks.FARMLAND.defaultBlockState());
				boolean grown = ripe.contains(crop);
				level.setBlockAndUpdate(crop, ((CropBlock) Blocks.WHEAT).getStateForAge(grown ? 7 : 2));
				if (!grown) young.add(crop);
			}
		}
		golems.put("wheat-farm", golem(level, session, f.offset(-5, 0, 1), "wheat-farm"));

		// A barrel in a fenced pen with its gate shut; the chest and lever off away from the fence, not steps over it.
		BlockPos g = Kit.yard(level, origin.offset(40, 0, 40), 7, 4);
		BlockPos storeBarrel = g.offset(3, 0, 0);
		pen(level, storeBarrel);
		BlockPos storeGate = storeBarrel.offset(-2, 0, 0);
		level.setBlockAndUpdate(storeGate, Blocks.OAK_FENCE_GATE.defaultBlockState().setValue(FenceGateBlock.FACING, Direction.EAST));
		barrel(level, storeBarrel, new ItemStack(Items.COBBLESTONE, 16), new ItemStack(Items.BRICK, 16));
		BlockPos storeChest = g.offset(-4, 0, -3);
		Kit.chest(level, storeChest);
		BlockPos storeLever = g.offset(-4, 0, 3);
		lever(level, storeLever);
		golems.put("fenced-store", golem(level, session, g.offset(-2, 0, 0), "fenced-store"));

		return new Scenes(golems, lever, toChest, dirt, axeBarrel, logChest, shearsBarrel, woolChest, floorChest, lamp, wheatChest, ripe, young,
			storeLever, storeChest, storeGate, storeBarrel);
	}

	private static CopperGolem golem(ServerLevel level, Smoke.Session session, BlockPos at, String example) {
		CopperGolem golem = Kit.golem(level, at);
		golem.setAttached(Owners.OWNER, session.player().getUUID());
		Program.Parsed parsed = Program.parse(example(example));
		check(parsed.ok(), example + " does not parse: " + parsed.problems());
		Programs.assign(golem, parsed.program());
		return golem;
	}

	/** The example as the README shows it: the same file. */
	private static String example(String name) {
		try (InputStream in = Examples.class.getResourceAsStream("/examples/" + name + ".golem")) {
			check(in != null, "no example file " + name);
			return new String(in.readAllBytes(), StandardCharsets.UTF_8);
		} catch (IOException e) {
			throw new IllegalStateException(e);
		}
	}

	/** A ring of fence two out from {@code middle}, joined as a fence built by hand is: set block by block, each joins only those after it. */
	private static void pen(ServerLevel level, BlockPos middle) {
		for (int pass = 0; pass < 2; pass++) {
			for (int dx = -2; dx <= 2; dx++) {
				for (int dz = -2; dz <= 2; dz++) {
					if (Math.max(Math.abs(dx), Math.abs(dz)) != 2) continue;
					BlockPos post = middle.offset(dx, 0, dz);
					level.setBlockAndUpdate(post, pass == 0 ? Blocks.OAK_FENCE.defaultBlockState()
						: net.minecraft.world.level.block.Block.updateFromNeighbourShapes(level.getBlockState(post), level, post));
				}
			}
		}
	}

	private static void barrel(ServerLevel level, BlockPos at, ItemStack... contents) {
		level.setBlockAndUpdate(at, Blocks.BARREL.defaultBlockState());
		Container barrel = Kit.containerAt(level, at);
		for (int slot = 0; slot < contents.length; slot++) barrel.setItem(slot, contents[slot]);
	}

	private static void lever(ServerLevel level, BlockPos at) {
		level.setBlockAndUpdate(at, Blocks.LEVER.defaultBlockState()
			.setValue(LeverBlock.FACE, AttachFace.FLOOR).setValue(LeverBlock.FACING, Direction.NORTH));
	}

	private static void flip(Smoke.Session session, BlockPos lever, boolean on) {
		Kit.ask(session, server -> {
			ServerLevel level = server.overworld();
			level.setBlockAndUpdate(lever, level.getBlockState(lever).setValue(LeverBlock.POWERED, on));
			return null;
		});
	}

	private static boolean powered(ServerLevel level, BlockPos lever) {
		return level.getBlockState(lever).getValue(LeverBlock.POWERED);
	}

	private static void drop(ServerLevel level, BlockPos at, ItemStack stack) {
		ItemEntity item = new ItemEntity(level, at.getX() + 0.5, at.getY(), at.getZ() + 0.5, stack, 0, 0, 0);
		item.setNoPickUpDelay();
		item.setUnlimitedLifetime();
		level.addFreshEntity(item);
	}

	private static int total(Container container) {
		int count = 0;
		for (int slot = 0; slot < container.getContainerSize(); slot++) count += container.getItem(slot).getCount();
		return count;
	}

	private static int wool(Container container) {
		int count = 0;
		for (int slot = 0; slot < container.getContainerSize(); slot++) {
			if (container.getItem(slot).is(ItemTags.WOOL)) count += container.getItem(slot).getCount();
		}
		return count;
	}

	/** Where every golem stands, what it holds and what stopped it last, for a failure to say. */
	private static String report(Smoke.Session session, Scenes scenes) {
		return Kit.ask(session, server -> {
			StringBuilder out = new StringBuilder();
			scenes.golems.forEach((name, golem) -> out.append("\n  ").append(name).append(" at ").append(golem.blockPosition().toShortString())
				.append(" holding ").append(golem.getMainHandItem()).append(", last failure ").append(Programs.lastFailure(golem)));
			ServerLevel level = server.overworld();
			out.append("\n  on the ground by the tree ").append(lying(level, scenes.dirt)).append(", by the pen ")
				.append(lying(level, scenes.shearsBarrel.offset(3, 0, 2))).append(", by the floor chest ").append(lying(level, scenes.floorChest));
			out.append("\n  log chest ").append(contents(Kit.containerAt(level, scenes.logChest))).append(", wool chest ")
				.append(contents(Kit.containerAt(level, scenes.woolChest))).append(", floor chest ").append(contents(Kit.containerAt(level, scenes.floorChest)))
				.append(", sapling ").append(level.getBlockState(scenes.dirt.above()).getBlock())
				.append("\n  wheat chest ").append(contents(Kit.containerAt(level, scenes.wheatChest))).append(", by it ").append(lying(level, scenes.wheatChest))
				.append(", ripe spots ").append(scenes.ripe.stream().map(crop -> level.getBlockState(crop) + " on " + level.getBlockState(crop.below())).toList());
			return out.toString();
		});
	}

	private static List<String> lying(ServerLevel level, BlockPos near) {
		return level.getEntitiesOfClass(ItemEntity.class, new net.minecraft.world.phys.AABB(near).inflate(5))
			.stream().map(item -> item.getItem() + " at " + item.blockPosition().toShortString()).toList();
	}

	private static List<String> contents(Container container) {
		List<String> held = new ArrayList<>();
		for (int slot = 0; slot < container.getContainerSize(); slot++) {
			if (!container.getItem(slot).isEmpty()) held.add(container.getItem(slot).toString());
		}
		return held;
	}
}
