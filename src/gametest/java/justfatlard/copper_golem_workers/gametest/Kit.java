package justfatlard.copper_golem_workers.gametest;

import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import java.util.function.Function;

import justfatlard.pandorical.gametest.Smoke;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.animal.golem.CopperGolem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;

/** What the tests share: a walled yard in the sky, chests, copper chests and a golem to work them. */
final class Kit {
	private Kit() {}

	static final String MOD_ID = "copper-golem-workers-justfatlard";

	static void prepare(Smoke.Session session) {
		command(session, "difficulty peaceful");
		command(session, "time set day");
		session.waitTicks(2);
	}

	static void command(Smoke.Session session, String command) {
		session.onServer(server -> server.getCommands().performPrefixedCommand(
			server.createCommandSourceStack().withPosition(session.player().position()), command));
	}

	static <T> T ask(Smoke.Session session, Function<MinecraftServer, T> question) {
		AtomicReference<T> answer = new AtomicReference<>();
		session.onServer(server -> answer.set(question.apply(server)));
		return answer.get();
	}

	/** Waits up to {@code most} ticks for {@code done}, asked once a second; returns how long it took, or -1. */
	static int waitFor(Smoke.Session session, int most, BooleanSupplier done) {
		for (int waited = 0; waited < most; waited += 20) {
			session.waitTicks(20);
			if (ask(session, server -> done.getAsBoolean())) return waited + 20;
		}
		return -1;
	}

	/** A stone floor walled four high, open above, clear of the world. Returns the block on the floor's centre. */
	static BlockPos yard(ServerLevel level, BlockPos near, int halfLength, int halfWidth) {
		BlockPos ground = near.offset(0, 24, 0);
		for (int dx = -halfLength - 1; dx <= halfLength + 1; dx++) {
			for (int dz = -halfWidth - 1; dz <= halfWidth + 1; dz++) {
				BlockPos at = ground.offset(dx, 0, dz);
				boolean edge = Math.abs(dx) > halfLength || Math.abs(dz) > halfWidth;
				level.setBlockAndUpdate(at, Blocks.STONE.defaultBlockState());
				for (int dy = 1; dy <= 6; dy++) {
					level.setBlockAndUpdate(at.above(dy), (edge && dy <= 4 ? Blocks.STONE : Blocks.AIR).defaultBlockState());
				}
			}
		}
		return ground.above();
	}

	static Container chest(ServerLevel level, BlockPos at, ItemStack... contents) {
		level.setBlockAndUpdate(at, Blocks.CHEST.defaultBlockState());
		return fill(level, at, contents);
	}

	static Container copperChest(ServerLevel level, BlockPos at, ItemStack... contents) {
		level.setBlockAndUpdate(at, Blocks.COPPER_CHEST.weathering().unaffected().defaultBlockState());
		return fill(level, at, contents);
	}

	private static Container fill(ServerLevel level, BlockPos at, ItemStack... contents) {
		if (!(level.getBlockEntity(at) instanceof BaseContainerBlockEntity container)) {
			throw new AssertionError("no container at " + at);
		}
		for (int slot = 0; slot < contents.length; slot++) container.setItem(slot, contents[slot]);
		return container;
	}

	static Container containerAt(ServerLevel level, BlockPos at) {
		if (!(level.getBlockEntity(at) instanceof BaseContainerBlockEntity container)) {
			throw new AssertionError("no container at " + at);
		}
		return container;
	}

	static int count(Container container, Item item) {
		int total = 0;
		for (int slot = 0; slot < container.getContainerSize(); slot++) {
			ItemStack stack = container.getItem(slot);
			if (stack.is(item)) total += stack.getCount();
		}
		return total;
	}

	static CopperGolem golem(ServerLevel level, BlockPos at) {
		CopperGolem golem = EntityTypes.COPPER_GOLEM.create(level, EntitySpawnReason.COMMAND);
		if (golem == null) throw new AssertionError("could not create a copper golem");
		golem.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0F, 0F);
		golem.setPersistenceRequired();
		level.addFreshEntity(golem);
		return golem;
	}

	/** One of the example programs, from the file the docs show. */
	static String example(String name) {
		try (java.io.InputStream in = Kit.class.getResourceAsStream("/examples/" + name + ".golem")) {
			check(in != null, "no example " + name);
			return new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
		} catch (java.io.IOException e) {
			throw new IllegalStateException(e);
		}
	}

	static void passed(String test) {
		System.out.println("[copper-golem-workers test] PASSED " + test);
	}

	static void said(String line) {
		System.out.println("[copper-golem-workers test] " + line);
	}

	static void check(boolean holds, String otherwise) {
		if (!holds) throw new AssertionError(otherwise);
	}
}
