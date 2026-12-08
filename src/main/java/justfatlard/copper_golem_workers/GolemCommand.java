package justfatlard.copper_golem_workers;

import java.util.List;

import net.minecraft.commands.arguments.StringArgument;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import net.minecraft.commands.suggestions.SuggestionProviders;
import justfatlard.pandorical.program.Program;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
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
					.then(net.minecraft.commands.Commands.argument("steps", StringArgument.greedyString()).executes(GolemCommand::set)))
				.then(net.minecraft.commands.Commands.literal("edit").executes(GolemCommand::edit))
				.then(net.minecraft.commands.Commands.literal("use")
					.then(net.minecraft.commands.Commands.argument("name", StringArgument.greedyString())
						.suggests(NAMES_WITH_SORT).executes(GolemCommand::use)))
				.then(net.minecraft.commands.Commands.literal("delete")
					.then(net.minecraft.commands.Commands.argument("name", StringArgument.greedyString())
						.suggests(OWN_NAMES).executes(GolemCommand::delete)))
				.then(net.minecraft.commands.Commands.literal("clear").executes(GolemCommand::clear))
				.then(net.minecraft.commands.Commands.literal("keep")
					.then(net.minecraft.commands.Commands.argument("offer", net.minecraft.commands.arguments.StringArgument.word()).executes(GolemCommand::keep))))
			.then(net.minecraft.commands.Commands.literal("programs").executes(GolemCommand::list))
			// The server's shelf and sharing, for players without the screen.
			.then(net.minecraft.commands.Commands.literal("share")
				.then(net.minecraft.commands.Commands.literal("server")
					.then(net.minecraft.commands.Commands.argument("name", StringArgument.greedyString())
						.suggests(OWN_NAMES).executes(GolemCommand::publish)))
				.then(net.minecraft.commands.Commands.argument("player", net.minecraft.commands.arguments.EntityArgument.player())
					.then(net.minecraft.commands.Commands.argument("name", StringArgument.greedyString())
						.suggests(OWN_NAMES).executes(GolemCommand::share))))
			.then(net.minecraft.commands.Commands.literal("shelf").executes(GolemCommand::shelf)
				.then(net.minecraft.commands.Commands.literal("use")
					.then(net.minecraft.commands.Commands.argument("name", StringArgument.greedyString())
						.suggests(SHELVED).executes(GolemCommand::shelfUse)))
				.then(net.minecraft.commands.Commands.literal("copy")
					.then(net.minecraft.commands.Commands.argument("name", StringArgument.greedyString())
						.suggests(SHELVED).executes(GolemCommand::shelfCopy)))
				.then(net.minecraft.commands.Commands.literal("remove")
					.then(net.minecraft.commands.Commands.argument("name", StringArgument.greedyString())
						.suggests(SHELVED).executes(GolemCommand::shelfRemove))))));
	}

	/** The server's shared programs by name. */
	private static final SuggestionProvider<CommandSourceStack> SHELVED = SuggestionProviders.serverOnly((server, context, builder) -> {
		for (Shelf.Shared shared : Shelf.all(server)) builder.suggest(shared.name());
		return builder.buildFuture();
	});

	/** The asking player's programs, the built-in sort among them. */
	private static final SuggestionProvider<CommandSourceStack> NAMES_WITH_SORT = SuggestionProviders.serverOnly(
		(server, context, builder) -> names(context.getSource().entity(), true, builder));

	/** The asking player's own programs. */
	private static final SuggestionProvider<CommandSourceStack> OWN_NAMES = SuggestionProviders.serverOnly(
		(server, context, builder) -> names(context.getSource().entity(), false, builder));

	/** The server's program of this name, case aside: the first, where two people shared one of a name. */
	private static Shelf.@Nullable Shared shelfNamed(CommandContext<CommandSourceStack> context) {
		String name = StringArgument.getString(context, "name").strip();
		for (Shelf.Shared shared : Shelf.all(context.getSource().getServer())) {
			if (shared.name().equalsIgnoreCase(name)) return shared;
		}
		context.getSource().sendFailure(Component.literal("The server has no program of that name: /golem shelf lists them"));
		return null;
	}

	/** {@code /golem shelf}: what is shared on the server, by whom, each with a [copy]. */
	private static int shelf(CommandContext<CommandSourceStack> context) {
		List<Shelf.Shared> shelf = Shelf.all(context.getSource().getServer());
		if (shelf.isEmpty()) {
			context.getSource().sendSuccess(() -> Component.literal("Nothing is shared on the server yet: /golem share server <name> shares one of yours"), false);
			return 0;
		}
		MutableComponent out = Component.literal("Shared on the server:");
		for (Shelf.Shared shared : shelf) {
			out.append("\n").append(Sharing.copyable(shared.program())).append(" by " + shared.authorName() + ": " + shared.text().strip().replace("\n", "; "));
		}
		context.getSource().sendSuccess(() -> out, false);
		return shelf.size();
	}

	/** {@code /golem shelf use <name>}: gives the golem looked at a program from the server, its own copy. */
	private static int shelfUse(CommandContext<CommandSourceStack> context) {
		CopperGolem golem = ownGolem(context.getSource());
		if (golem == null) return 0;
		Shelf.Shared shared = shelfNamed(context);
		if (shared == null) return 0;
		Programs.Assignment before = Programs.of(golem);
		Programs.assign(golem, shared.program(), before == null ? golem.blockPosition() : before.home());
		context.getSource().sendSuccess(() -> Component.literal("It runs " + shared.name() + ", by " + shared.authorName()), false);
		return 1;
	}

	/** {@code /golem shelf copy <name>}: keeps a program from the server among the player's own, to change. */
	private static int shelfCopy(CommandContext<CommandSourceStack> context) {
		ServerPlayer player = context.getSource().getPlayer();
		Shelf.Shared shared = player == null ? null : shelfNamed(context);
		if (shared == null) return 0;
		boolean[] kept = new boolean[1];
		Library.Saved saved = Library.keep(player, shared.name(), shared.text(), kept);
		if (!kept[0]) {
			context.getSource().sendFailure(Component.literal("Your programs are full: /golem program delete <name> makes room"));
			return 0;
		}
		context.getSource().sendSuccess(() -> Component.literal("Kept as " + saved.name()), false);
		return 1;
	}

	/** {@code /golem shelf remove <name>}: takes a program off the server, for who shared it or an operator. */
	private static int shelfRemove(CommandContext<CommandSourceStack> context) {
		ServerPlayer player = context.getSource().getPlayer();
		Shelf.Shared shared = player == null ? null : shelfNamed(context);
		if (shared == null) return 0;
		if (!Shelf.mayRemove(player, shared)) {
			context.getSource().sendFailure(Component.literal("Only " + shared.authorName() + ", who shared it, or an operator takes it off"));
			return 0;
		}
		Shelf.remove(context.getSource().getServer(), shared.id());
		context.getSource().sendSuccess(() -> Component.literal("Took " + shared.name() + " off the server"), false);
		return 1;
	}

	/** {@code /golem share server <name>}: puts one of the player's programs on the server, or updates it there. */
	private static int publish(CommandContext<CommandSourceStack> context) {
		ServerPlayer player = context.getSource().getPlayer();
		if (player == null) return 0;
		Library.Saved saved = named(player, StringArgument.getString(context, "name"), false);
		if (saved == null) {
			context.getSource().sendFailure(Component.literal("You have no program of that name to share; Sort is built in"));
			return 0;
		}
		String why = Shelf.publish(player, saved);
		if (why != null) {
			context.getSource().sendFailure(Component.literal(why));
			return 0;
		}
		context.getSource().sendSuccess(() -> Component.literal(saved.name() + " is on the server for everyone"), false);
		return 1;
	}

	/** {@code /golem share <player> <name>}: offers another player a copy of one of the player's programs. */
	private static int share(CommandContext<CommandSourceStack> context) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
		ServerPlayer player = context.getSource().getPlayer();
		if (player == null) return 0;
		ServerPlayer other = net.minecraft.commands.arguments.EntityArgument.getPlayer(context, "player");
		Library.Saved saved = named(player, StringArgument.getString(context, "name"), true);
		if (saved == null || other == player) {
			context.getSource().sendFailure(Component.literal(other == player ? "That is you" : "You have no program of that name: /golem programs lists them"));
			return 0;
		}
		Sharing.offer(player, other, saved);
		context.getSource().sendSuccess(() -> Component.literal("Offered " + saved.name() + " to " + other.getGameProfile().name()), false);
		return 1;
	}

	private static java.util.concurrent.CompletableFuture<com.mojang.brigadier.suggestion.Suggestions> names(
			@Nullable Entity asker, boolean withSort, com.mojang.brigadier.suggestion.SuggestionsBuilder builder) {
		if (asker instanceof ServerPlayer player) {
			for (Library.Saved saved : withSort ? Library.all(player) : Library.own(player)) builder.suggest(saved.name());
		}
		return builder.buildFuture();
	}

	/** {@code /golem programs}: the player's programs, by name, with how many more they may keep. */
	private static int list(CommandContext<CommandSourceStack> context) {
		ServerPlayer player = context.getSource().getPlayer();
		if (player == null) return 0;
		MutableComponent out = Component.empty();
		for (Library.Saved saved : Library.all(player)) {
			out.append(Sharing.copyable(saved)).append(saved.isSort() ? " (built in)" : "")
				.append(saved.colour() == null ? "" : " [" + saved.colour().getSerializedName().replace('_', ' ') + "]")
				.append(": " + saved.text().strip().replace("\n", "; ") + "\n");
		}
		int room = Library.most(player.level().getServer()) - Library.own(player).size();
		out.append(Math.max(0, room) + " more may be kept");
		context.getSource().sendSuccess(() -> out, false);
		return Library.own(player).size();
	}

	/** {@code /golem program use <name>}: gives the golem looked at one of the player's programs, Sort included. */
	private static int use(CommandContext<CommandSourceStack> context) {
		CopperGolem golem = ownGolem(context.getSource());
		if (golem == null) return 0;
		Library.Saved saved = named(context.getSource().getPlayer(), StringArgument.getString(context, "name"), true);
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
		Library.Saved saved = named(player, StringArgument.getString(context, "name"), false);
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
		context.getSource().sendSuccess(() -> Sharing.copyable(program).copy().append(":\n" + program.text().strip()
			+ (failed == null ? "" : "\nLast run stopped at " + failed)), false);
		return 1;
	}

	/** {@code /golem program keep <offer>}: keeps a program another player shared, from the chat line offering it. */
	private static int keep(CommandContext<CommandSourceStack> context) {
		ServerPlayer player = context.getSource().getPlayer();
		if (player == null) return 0;
		if (Sharing.keep(player, net.minecraft.commands.arguments.StringArgument.getString(context, "offer"))) return 1;
		context.getSource().sendFailure(Component.literal("That offer has run out, or was answered"));
		return 0;
	}

	private static int set(CommandContext<CommandSourceStack> context) {
		CopperGolem golem = ownGolem(context.getSource());
		if (golem == null) return 0;
		Program.Parsed parsed = Program.parse(StringArgument.getString(context, "steps"));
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
