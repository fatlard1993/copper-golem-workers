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
 * by {@code ;} on the command line. Only a golem's owner sets, edits or clears its program; anyone may
 * read it. {@code edit} opens the program screen; the rest is the way in for players without
 * Pandorical, and for typing a program faster than clicking it.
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
				.then(net.minecraft.commands.Commands.literal("use")
					.then(net.minecraft.commands.Commands.argument("name", StringArgumentType.greedyString())
						.suggests((context, builder) -> names(context.getSource(), true, builder)).executes(GolemCommand::use)))
				.then(net.minecraft.commands.Commands.literal("delete")
					.then(net.minecraft.commands.Commands.argument("name", StringArgumentType.greedyString())
						.suggests((context, builder) -> names(context.getSource(), false, builder)).executes(GolemCommand::delete)))
				.then(net.minecraft.commands.Commands.literal("clear").executes(GolemCommand::clear)))
			.then(net.minecraft.commands.Commands.literal("programs").executes(GolemCommand::list))));
	}

	private static java.util.concurrent.CompletableFuture<com.mojang.brigadier.suggestion.Suggestions> names(
			CommandSourceStack source, boolean withSort, com.mojang.brigadier.suggestion.SuggestionsBuilder builder) {
		ServerPlayer player = source.getPlayer();
		if (player != null) {
			for (Library.Saved saved : withSort ? Library.all(player) : Library.own(player)) builder.suggest(saved.name());
		}
		return builder.buildFuture();
	}

	/** {@code /golem programs}: the player's programs, by name, with how many more they may keep. */
	private static int list(CommandContext<CommandSourceStack> context) {
		ServerPlayer player = context.getSource().getPlayer();
		if (player == null) return 0;
		StringBuilder out = new StringBuilder();
		for (Library.Saved saved : Library.all(player)) {
			out.append(saved.name()).append(saved.isSort() ? " (built in)" : "")
				.append(saved.colour() == null ? "" : " [" + saved.colour().getSerializedName().replace('_', ' ') + "]")
				.append(": ").append(saved.text().strip().replace("\n", "; ")).append('\n');
		}
		int room = Library.most(player.level().getServer()) - Library.own(player).size();
		out.append(Math.max(0, room)).append(" more may be kept");
		context.getSource().sendSuccess(() -> Component.literal(out.toString()), false);
		return Library.own(player).size();
	}

	/** {@code /golem program use <name>}: gives the golem looked at one of the player's programs, Sort included. */
	private static int use(CommandContext<CommandSourceStack> context) {
		CopperGolem golem = ownGolem(context.getSource());
		if (golem == null) return 0;
		Library.Saved saved = named(context.getSource().getPlayer(), StringArgumentType.getString(context, "name"), true);
		if (saved == null) {
			context.getSource().sendFailure(Component.translatableWithFallback(
				"command.copper-golem-workers-justfatlard.no_such", "You have no program of that name: /golem programs lists them"));
			return 0;
		}
		Programs.Assignment before = Programs.of(golem);
		Programs.assign(golem, saved, before == null ? golem.blockPosition() : before.home());
		context.getSource().sendSuccess(() -> Component.translatableWithFallback(
			"command.copper-golem-workers-justfatlard.uses", "It runs %s", saved.name()), false);
		return 1;
	}

	/** {@code /golem program delete <name>}: deletes one of the player's programs; their loaded golems running it sort again. */
	private static int delete(CommandContext<CommandSourceStack> context) {
		ServerPlayer player = context.getSource().getPlayer();
		if (player == null) return 0;
		Library.Saved saved = named(player, StringArgumentType.getString(context, "name"), false);
		if (saved == null) {
			context.getSource().sendFailure(Component.translatableWithFallback(
				"command.copper-golem-workers-justfatlard.no_such_own", "You have no program of that name to delete; Sort is built in"));
			return 0;
		}
		Library.delete(player, saved.id());
		Programs.deleted(player, saved.id());
		context.getSource().sendSuccess(() -> Component.translatableWithFallback(
			"command.copper-golem-workers-justfatlard.deleted", "Deleted %s", saved.name()), false);
		return 1;
	}

	/** The player's program of this name, case aside; Sort only when {@code withSort}. */
	private static Library.@Nullable Saved named(@Nullable ServerPlayer player, String name, boolean withSort) {
		if (player == null) return null;
		for (Library.Saved saved : withSort ? Library.all(player) : Library.own(player)) {
			if (saved.name().equalsIgnoreCase(name.strip())) return saved;
		}
		return null;
	}

	private static int show(CommandContext<CommandSourceStack> context) {
		CopperGolem golem = lookedAt(context.getSource());
		if (golem == null) return 0;
		Programs.Assignment assignment = Programs.of(golem);
		String failed = Programs.lastFailure(golem);
		Library.Saved program = assignment == null ? Library.SORT : assignment.program();
		context.getSource().sendSuccess(() -> Component.literal(program.name() + ":\n" + program.text().strip()
			+ (failed == null ? "" : "\nLast run stopped at " + failed)), false);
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
		boolean[] kept = new boolean[1];
		Library.Saved saved = Library.keep(context.getSource().getPlayer(), "Typed", parsed.program().print(), kept);
		Programs.assign(golem, saved, golem.blockPosition());
		context.getSource().sendSuccess(() -> kept[0]
			? Component.translatableWithFallback("command.copper-golem-workers-justfatlard.set",
				"Its program, kept as %s, homed where it stands:\n%s", saved.name(), parsed.program().print().strip())
			: Component.translatableWithFallback("command.copper-golem-workers-justfatlard.set_full",
				"Its program, homed where it stands; your programs are full, so it is not among them (/golem program delete <name> makes room):\n%s", parsed.program().print().strip()), false);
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
