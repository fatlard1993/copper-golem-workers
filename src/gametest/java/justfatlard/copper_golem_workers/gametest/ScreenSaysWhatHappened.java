package justfatlard.copper_golem_workers.gametest;

import java.lang.reflect.Field;
import java.util.Map;
import java.util.function.Function;
import justfatlard.copper_golem_workers.Library;
import justfatlard.copper_golem_workers.Owners;
import justfatlard.copper_golem_workers.ProgramScreen;
import justfatlard.copper_golem_workers.Programs;
import justfatlard.pandorical.api.PandoricalApi;
import justfatlard.pandorical.gametest.Smoke;
import justfatlard.pandorical.protocol.ScreenActionC2S;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.animal.golem.CopperGolem;

import static justfatlard.copper_golem_workers.gametest.Kit.check;

/**
 * What the program screen shows on the player's own screen: what it says is covered by no button, a
 * program pasted into one line shows as its lines, every step the docs give has a button and a box for
 * each part of it, and the step a golem failed at is told.
 */
public final class ScreenSaysWhatHappened implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		Smoke.run(context, Kit.MOD_ID, session -> {
			Kit.prepare(session);
			CopperGolem golem = Kit.ask(session, server -> {
				BlockPos center = Kit.yard(server.overworld(), session.player().blockPosition().offset(40, 0, -40), 5, 3);
				CopperGolem made = Kit.golem(server.overworld(), center);
				made.setAttached(Owners.OWNER, session.player().getUUID());
				session.player().teleportTo(center.getX() + 0.5, center.getY(), center.getZ() + 2.5);
				return made;
			});
			session.waitTicks(20);
			Kit.ask(session, server -> {
				ProgramScreen.open(session.player(), golem);
				return null;
			});
			press(session, "new", Map.of());
			check(!on(context, shown -> shown.containsKey("said") && text(shown.get("said")).isEmpty()), "a new program is not said to be unsaved");
			String covering = on(context, shown -> {
				Object said = shown.get("said");
				for (Map.Entry<String, Object> one : shown.entrySet()) {
					Object button = one.getValue();
					if (button.getClass().getSimpleName().equals("ButtonComponent")
						&& is(button, "getX") < is(said, "getX") + 60 && is(button, "getX") + is(button, "getWidth") > is(said, "getX")
						&& is(button, "getY") < is(said, "getY") + 9 && is(button, "getY") + is(button, "getHeight") > is(said, "getY")) return one.getKey();
				}
				return null;
			});
			check(covering == null, "what the screen says is written across its " + covering + " button");

			press(session, "add:give", Map.of());
			check(on(context, shown -> "any".equals(box(shown, "f:0:0")) && "clicker".equals(box(shown, "f:0:1"))), "the give step has no box for what it gives and to whom");

			press(session, "new", Map.of());
			press(session, "view:text", Map.of());
			press(session, "add:line", Map.of());
			press(session, "line:0", Map.of("text", "take any from nearest chest; trade diamond for 2 emerald; wait 5"));
			check(on(context, shown -> "wait 5".equals(box(shown, "line:2"))), "a program pasted into one line still shows as one line");
			press(session, "view:blocks", Map.of());
			check(on(context, shown -> "2 emerald".equals(box(shown, "f:1:1"))), "a trade's price has no box");
			press(session, "close", Map.of());

			Kit.ask(session, server -> {
				Library.Saved lost = new Library.Saved(java.util.UUID.randomUUID(), "Lost", null, "take any from nearest chest\n");
				check(Library.put(session.player(), lost), "the player could not keep a program");
				Programs.assign(golem, lost, golem.blockPosition());
				return null;
			});
			check(Kit.waitFor(session, 600, () -> Kit.ask(session, server -> Programs.lastFailure(golem) != null)) > 0, "a take with no chest anywhere did not fail");
			Kit.ask(session, server -> {
				ProgramScreen.open(session.player(), golem);
				return null;
			});
			session.waitTicks(5);
			String why = Kit.ask(session, server -> Programs.lastFailure(golem));
			String told = on(context, shown -> text(shown.get("said")));
			check(told.contains(why), "the golem failed (" + why + ") and its programs say \"" + told + "\"");
			press(session, "close", Map.of());
		});
		Kit.passed("ScreenSaysWhatHappened");
	}

	private static void press(Smoke.Session session, String component, Map<String, String> data) {
		Kit.ask(session, server -> {
			String screen = PandoricalApi.screensImpl().openScreenId(session.player().getUUID());
			check(screen != null, "the program screen is not open for " + component);
			PandoricalApi.screensImpl().handleAction(session.player(), new ScreenActionC2S(screen, component, "click", data));
			return null;
		});
		session.waitTicks(4);
	}

	/** Asks the client of the components on its open screen, by id. */
	private static <T> T on(ClientGameTestContext context, Function<Map<String, Object>, T> question) {
		return context.computeOnClient(mc -> {
			check(mc.gui.screen() != null, "no screen is open on the client");
			@SuppressWarnings("unchecked") Map<String, Object> shown =
				(Map<String, Object>) field(field(mc.gui.screen(), "components"), "componentIndex");
			return question.apply(shown);
		});
	}

	private static String box(Map<String, Object> shown, String id) {
		Object box = shown.get(id);
		return box != null && box.getClass().getSimpleName().equals("TextInputComponent") ? (String) ask(box, "getValue") : null;
	}

	@SuppressWarnings("unchecked")
	private static String text(Object component) {
		return ((Map<String, String>) field(component, "props")).getOrDefault("text", "");
	}

	private static int is(Object component, String measure) {
		return (int) ask(component, measure);
	}

	private static Object ask(Object component, String method) {
		try {
			return component.getClass().getMethod(method).invoke(component);
		} catch (ReflectiveOperationException e) {
			throw new AssertionError(e);
		}
	}

	/** A field by name, on the object's own class or one it extends: a mod's tests cannot name Pandorical's client classes. */
	private static Object field(Object on, String name) {
		for (Class<?> in = on.getClass(); in != null; in = in.getSuperclass()) {
			try {
				Field field = in.getDeclaredField(name);
				field.setAccessible(true);
				return field.get(on);
			} catch (NoSuchFieldException above) {
				continue;
			} catch (IllegalAccessException e) {
				throw new AssertionError(e);
			}
		}
		throw new AssertionError("no " + name + " in " + on.getClass());
	}
}
