package justfatlard.copper_golem_workers;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import justfatlard.copper_golem_workers.program.Program;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.golem.CopperGolem;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * {@code /golem program}: the program of the copper golem you are looking at, in text. Steps are split
 * by {@code ;} on the command line. Only a golem's owner sets or clears its program; anyone may read
 * it. The way in until the program screen comes.
 */
final class GolemCommand {
	private GolemCommand() {}

	private static final double LOOK_REACH = 8.0;

	static void register() {
		CommandRegistrationCallback.EVENT.register((dispatcher, registry, environment) -> dispatcher.register(
			net.minecraft.commands.Commands.literal("golem").then(net.minecraft.commands.Commands.literal("program")
				.executes(GolemCommand::show)
				.then(net.minecraft.commands.Commands.literal("set")
					.then(net.minecraft.commands.Commands.argument("steps", StringArgumentType.greedyString()).executes(GolemCommand::set)))
				.then(net.minecraft.commands.Commands.literal("edit").executes(GolemCommand::edit))
				.then(net.minecraft.commands.Commands.literal("clear").executes(GolemCommand::clear)))));
	}

	private static int show(CommandContext<CommandSourceStack> context) {
		CopperGolem golem = lookedAt(context.getSource());
		if (golem == null) return 0;
		Programs.Assignment assignment = Programs.of(golem);
		String failed = Programs.lastFailure(golem);
		context.getSource().sendSuccess(() -> assignment == null
			? Component.translatableWithFallback("command.copper-golem-workers-justfatlard.no_program", "It sorts: it has no program")
			: Component.literal(assignment.text().strip() + (failed == null ? "" : "\nLast run stopped at " + failed)), false);
		return 1;
	}

	private static int set(CommandContext<CommandSourceStack> context) {
		CopperGolem golem = ownGolem(context.getSource());
		if (golem == null) return 0;
		Program.Parsed parsed = Program.parse(StringArgumentType.getString(context, "steps"));
		if (!parsed.ok()) {
			for (Program.Problem problem : parsed.problems()) {
				context.getSource().sendFailure(Component.literal(problem.message()));
			}
			return 0;
		}
		if (parsed.program().steps().isEmpty()) {
			context.getSource().sendFailure(Component.translatableWithFallback(
				"command.copper-golem-workers-justfatlard.empty", "A program needs at least one step"));
			return 0;
		}
		Programs.assign(golem, parsed.program());
		context.getSource().sendSuccess(() -> Component.translatableWithFallback(
			"command.copper-golem-workers-justfatlard.set", "Its program, homed where it stands:\n%s", parsed.program().print().strip()), false);
		return 1;
	}

	private static int edit(CommandContext<CommandSourceStack> context) {
		CopperGolem golem = ownGolem(context.getSource());
		if (golem == null) return 0;
		ServerPlayer player = context.getSource().getPlayer();
		if (!ProgramScreen.canShow(player)) {
			context.getSource().sendFailure(Component.translatableWithFallback(
				"command.copper-golem-workers-justfatlard.no_screen", "The program screen needs Pandorical on your side; /golem program set works without it"));
			return 0;
		}
		ProgramScreen.open(player, golem);
		return 1;
	}

	private static int clear(CommandContext<CommandSourceStack> context) {
		CopperGolem golem = ownGolem(context.getSource());
		if (golem == null) return 0;
		Programs.clear(golem);
		context.getSource().sendSuccess(() -> Component.translatableWithFallback(
			"command.copper-golem-workers-justfatlard.cleared", "It sorts again"), false);
		return 1;
	}

	private static @Nullable CopperGolem ownGolem(CommandSourceStack source) {
		CopperGolem golem = lookedAt(source);
		if (golem == null) return null;
		ServerPlayer player = source.getPlayer();
		if (player == null || !player.getUUID().equals(Owners.of(golem))) {
			source.sendFailure(Component.translatableWithFallback(
				"command.copper-golem-workers-justfatlard.not_yours", "Only its owner can program it. Sneak and use an unowned golem to claim it."));
			return null;
		}
		return golem;
	}

	private static @Nullable CopperGolem lookedAt(CommandSourceStack source) {
		ServerPlayer player = source.getPlayer();
		if (player == null) {
			source.sendFailure(Component.literal("Only a player can look at a golem"));
			return null;
		}
		Vec3 eyes = player.getEyePosition();
		Vec3 end = eyes.add(player.getViewVector(1F).scale(LOOK_REACH));
		AABB sweep = player.getBoundingBox().expandTowards(player.getViewVector(1F).scale(LOOK_REACH)).inflate(1.0);
		EntityHitResult hit = ProjectileUtil.getEntityHitResult(player, eyes, end, sweep,
			(Entity entity) -> entity instanceof CopperGolem && Owners.isWorker(entity), LOOK_REACH * LOOK_REACH);
		if (hit == null || !(hit.getEntity() instanceof CopperGolem golem)) {
			source.sendFailure(Component.translatableWithFallback(
				"command.copper-golem-workers-justfatlard.look", "Look at a copper golem"));
			return null;
		}
		return golem;
	}
}
