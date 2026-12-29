package justfatlard.copper_golem_workers.gametest;

import static justfatlard.copper_golem_workers.gametest.Kit.check;

import java.util.List;
import java.util.Map;
import java.util.Set;
import justfatlard.copper_golem_workers.LeftAlone;
import justfatlard.copper_golem_workers.Owners;
import justfatlard.copper_golem_workers.ProgramScreen;
import justfatlard.copper_golem_workers.puzzle.Match;
import justfatlard.pandorical.api.Capabilities;
import justfatlard.pandorical.api.PandoricalApi;
import justfatlard.pandorical.gametest.Smoke;
import justfatlard.pandorical.protocol.ScreenActionC2S;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.Permissions;
import net.minecraft.server.players.NameAndId;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.animal.golem.CopperGolem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** Two players, a golem each: what one says to leave alone the other's golem leaves alone too, and only who said it, or an operator, can take it back. */
public final class OthersLists implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		if (!Smoke.full()) return;
		Smoke.run(context, Kit.MOD_ID, session -> {
			Kit.prepare(session);
			Scene scene = Kit.ask(session, server -> {
				ServerLevel level = server.overworld();
				ServerPlayer me = session.player(), friend = Match.somebodyElse(server, "Friend");
				PandoricalApi.registerPlayerCapabilities(friend.getUUID(), Set.of(Capabilities.SCREENS));
				server.getPlayerList().op(new NameAndId(me.getGameProfile()));
				check(!friend.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER), "the friend is an operator, so this asks nothing");
				check(me.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER), "the player is no operator, so this asks nothing");

				BlockPos center = Kit.yard(level, me.blockPosition().offset(0, 0, 40), 7, 4);
				BlockPos mine = center.offset(4, 0, 0), theirs = center.offset(-4, 0, 0);
				Kit.chest(level, mine, new ItemStack(Items.COBBLESTONE));
				Kit.chest(level, theirs, new ItemStack(Items.COBBLESTONE));
				CopperGolem golem = golem(level, center.offset(1, 0, 0), me), other = golem(level, center.offset(-1, 0, 0), friend);

				leaveAlone(me, golem, mine);
				leaveAlone(friend, other, theirs);
				check(LeftAlone.all(level).size() == 2, "two chests clicked, and on the list: " + LeftAlone.all(level));
				for (BlockPos chest : List.of(mine, theirs)) for (CopperGolem each : List.of(golem, other)) {
					check(LeftAlone.covers(level, each, chest), "a golem would sort a chest another player said to leave alone");
				}

				remove(friend, other, entry(level, mine));
				check(LeftAlone.covers(level, golem, mine), "somebody took another player's chest off the list");
				remove(friend, other, entry(level, theirs));
				check(!LeftAlone.covers(level, golem, theirs), "who put a chest on the list could not take it off");
				return new Scene(friend, golem, other, theirs);
			});
			// Two clicks closer together than this count as one.
			session.waitTicks(10);
			Kit.ask(session, server -> {
				ServerLevel level = server.overworld();
				leaveAlone(scene.friend, scene.other, scene.theirs);
				check(LeftAlone.covers(level, scene.golem, scene.theirs), "the friend's chest did not go back on the list");
				remove(session.player(), scene.golem, entry(level, scene.theirs));
				check(!LeftAlone.covers(level, scene.golem, scene.theirs), "an operator could not take another player's chest off the list");
				return null;
			});
		});
		Kit.passed("OthersLists");
	}

	private record Scene(ServerPlayer friend, CopperGolem golem, CopperGolem other, BlockPos theirs) {}

	private static CopperGolem golem(ServerLevel level, BlockPos at, ServerPlayer owner) {
		CopperGolem golem = Kit.golem(level, at);
		golem.setAttached(Owners.OWNER, owner.getUUID());
		golem.setNoAi(true);
		return golem;
	}

	private static void leaveAlone(ServerPlayer player, CopperGolem golem, BlockPos chest) {
		press(player, golem, "leave:chest");
		UseBlockCallback.EVENT.invoker().interact(player, player.level(), InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(chest), Direction.UP, chest, false));
	}

	private static void remove(ServerPlayer player, CopperGolem golem, LeftAlone.Entry entry) {
		press(player, golem, "unleave:" + entry.id());
	}

	private static LeftAlone.Entry entry(ServerLevel level, BlockPos at) {
		return LeftAlone.all(level).stream().filter(entry -> entry.holds(at)).findFirst().orElseThrow(() -> new AssertionError("nothing on the list holds " + at));
	}

	private static void press(ServerPlayer player, CopperGolem golem, String button) {
		player.teleportTo((ServerLevel) golem.level(), golem.getX(), golem.getY(), golem.getZ() + 1.5, Set.of(), 180F, 0F, true);
		ProgramScreen.open(player, golem);
		String screen = PandoricalApi.screensImpl().openScreenId(player.getUUID());
		check(screen != null, "the program screen did not open for " + player.getGameProfile().name());
		PandoricalApi.screensImpl().handleAction(player, new ScreenActionC2S(screen, button, "click", Map.of()));
	}
}
