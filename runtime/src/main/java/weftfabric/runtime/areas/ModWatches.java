/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.areas;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Predicate;

import org.jetbrains.annotations.Nullable;

/**
 * What {@link QuietCheck} asks Carpet, Carpet TIS Addition and Let Me Peek, and what other mods have to make before the first
 * fork. Everything is looked up once. If something is not there, the mod has changed, and nobody knows what is right for it.
 */
final class ModWatches {
	/**
	 * Rules that somebody has read, with values other than the usual one. Those that begin with "command" only say who may use a
	 * command.
	 */
	private static final Set<String> GOOD_RULES = Set.of("stackableShulkerBoxes", "updateSuppressionSimulator");
	/** Shows the time of the last ticks after each tick, and no turn asks for it. */
	private static final String TICK_TIMES = "__tps";

	private ModWatches() { }

	static void addTo(List<QuietCheck.Watch> watches, Predicate<String> isLoaded) throws ReflectiveOperationException {
		if (isLoaded.test("carpet")) addCarpet(watches);
		if (isLoaded.test("carpet-tis-addition")) addTis(watches);
		if (isLoaded.test("peekmod")) addPeek(watches);
		// two areas would make two of them
		if (isLoaded.test("audioplayer")) type("de.maxhenkel.audioplayer.audioplayback.PlayerManager").getMethod("instance").invoke(null);
		if (isLoaded.test("servermessages")) type("de.arvitus.servermessages.Config").getMethod("get", String.class).invoke(null, "");
	}

	private static void addCarpet(List<QuietCheck.Watch> watches) throws ReflectiveOperationException {
		addLoggers(watches, type("carpet.logging.LoggerRegistry"));

		Class<?> spawns = type("carpet.utils.SpawnReporter");
		Field mocking = field(spawns, "mockSpawns"), tracking = field(spawns, "spawnTrackingStartTime");
		watches.add(() -> get(() -> mocking.getBoolean(null) || tracking.getInt(null) != 0) ? "/spawn of Carpet counts mobs" : null);

		Field profiling = field(type("carpet.utils.CarpetProfiler"), "tick_health_requested");
		watches.add(() -> get(() -> profiling.getInt(null) != 0) ? "/profile of Carpet runs" : null);

		Field minds = field(type("carpet.utils.MobAI"), "aiTrackers");
		watches.add(() -> get(() -> !((Map<?, ?>) minds.get(null)).isEmpty()) ? "/track of Carpet follows mobs" : null);

		addScripts(watches);
		watches.add(rules());
	}

	private static void addTis(List<QuietCheck.Watch> watches) throws ReflectiveOperationException {
		addLoggers(watches, type("carpettisaddition.logging.TISAdditionLoggerRegistry"));
		Field tracking = field(type("carpettisaddition.commands.AbstractTracker"), "tracking");

		for (String name : List.of("lifetime.LifeTimeTracker", "raid.RaidTracker")) {
			Object tracker = type("carpettisaddition.commands." + name).getMethod("getInstance").invoke(null);
			watches.add(() -> get(() -> tracking.getBoolean(tracker)) ? "a tracker of Carpet TIS Addition runs" : null);
		}
	}

	/** For each logger there is a switch whose name begins like this. It is on while somebody who is online listens. */
	private static void addLoggers(List<QuietCheck.Watch> watches, Class<?> registry) {
		Field[] switches = List.of(registry.getDeclaredFields()).stream()
				.filter(field -> field.getName().startsWith("__") && field.getType() == boolean.class && Modifier.isStatic(field.getModifiers()))
				.filter(field -> !field.getName().equals(TICK_TIMES)).toArray(Field[]::new);
		if (switches.length == 0) throw new IllegalStateException(registry + " has no switches");

		watches.add(() -> get(() -> {
			for (Field one : switches) {
				if (one.getBoolean(null)) return "somebody listens to the logger " + one.getName().substring(2);
			}

			return null;
		}));
	}

	/** A script can be loaded, or an event has a listener that was written in the chat. */
	private static void addScripts(List<QuietCheck.Watch> watches) throws ReflectiveOperationException {
		Field server = field(type("carpet.CarpetServer"), "scriptServer"), modules = field(type("carpet.script.CarpetScriptServer"), "modules");
		Class<?> event = type("carpet.script.CarpetEventServer$Event");
		Field listeners = field(type("carpet.script.CarpetEventServer$CallbackList"), "callList"), handler = field(event, "handler");
		List<Object> handlers = new ArrayList<>();
		for (Object one : ((Map<?, ?>) field(event, "byName").get(null)).values()) handlers.add(handler.get(one));
		Object[] all = handlers.toArray();

		watches.add(() -> get(() -> {
			Object scripts = server.get(null);
			if (scripts == null) return null;
			if (!((Map<?, ?>) modules.get(scripts)).isEmpty()) return "a script of Carpet is loaded";

			for (Object one : all) {
				if (!((Collection<?>) listeners.get(one)).isEmpty()) return "a script of Carpet waits for something";
			}

			return null;
		}));
	}

	/** Hundreds of rules, and most of them nobody has read. They are only looked at again after one was changed. */
	private static QuietCheck.Watch rules() throws ReflectiveOperationException {
		Class<?> manager = type("carpet.api.settings.SettingsManager"), observer = type("carpet.api.settings.SettingsManager$RuleObserver"), rule = type("carpet.api.settings.CarpetRule");
		Method managers = type("carpet.CarpetServer").getMethod("forEachManager", Consumer.class), list = manager.getMethod("getCarpetRules");
		Method name = rule.getMethod("name"), isUsual = type("carpet.api.settings.RuleHelper").getMethod("isInDefaultValue", rule);

		RuleWatch ret = new RuleWatch(() -> {
			List<Object> changed = new ArrayList<>();

			for (Object one : all(managers, list)) {
				if (!(Boolean) isUsual.invoke(null, one)) changed.add(name.invoke(one));
			}

			return changed.stream().map(Object::toString).filter(one -> !GOOD_RULES.contains(one) && !one.startsWith("command")).sorted().findFirst().orElse(null);
		});

		manager.getMethod("registerGlobalRuleObserver", observer).invoke(null, Proxy.newProxyInstance(observer.getClassLoader(), new Class<?>[]{observer}, (proxy, method, arguments) -> {
			if (method.getDeclaringClass() == Object.class) return method.invoke(ret, arguments);

			ret.isOld = true;
			return null;
		}));
		return ret;
	}

	private static List<Object> all(Method managers, Method list) throws ReflectiveOperationException {
		List<Object> found = new ArrayList<>(), ret = new ArrayList<>();
		managers.invoke(null, (Consumer<Object>) found::add);
		for (Object manager : found) ret.addAll((Collection<?>) list.invoke(manager));
		return ret;
	}

	private static final class RuleWatch implements QuietCheck.Watch {
		private final Question<@Nullable String> search;
		private boolean isOld = true;
		private @Nullable String answer;

		private RuleWatch(Question<@Nullable String> search) {
			this.search = search;
		}

		@Override
		public @Nullable String get() {
			if (isOld) {
				String rule = ModWatches.get(search);
				answer = rule == null ? null : "nobody has read what the rule " + rule + " of Carpet does";
				isOld = false;
			}

			return answer;
		}
	}

	/** While somebody peeks, the death of one player moves another one. */
	private static void addPeek(List<QuietCheck.Watch> watches) throws ReflectiveOperationException {
		Class<?> registry = type("com.peek.manager.ManagerRegistry"), manager = type("com.peek.manager.PeekSessionManager");
		Object sessions = registry.getMethod("getManager", Class.class).invoke(registry.getMethod("getInstance").invoke(null), manager);
		Map<?, ?> active = (Map<?, ?>) field(manager, "activeSessions").get(sessions);
		watches.add(() -> active.isEmpty() ? null : "somebody peeks into the inventory of another player");
	}

	private static Class<?> type(String name) throws ClassNotFoundException {
		return Class.forName(name);
	}

	private static Field field(Class<?> type, String name) throws NoSuchFieldException {
		Field ret = type.getDeclaredField(name);
		ret.setAccessible(true);
		return ret;
	}

	private interface Question<T> {
		T ask() throws ReflectiveOperationException;
	}

	/** Everything was looked up before, so nothing can be missing. */
	private static <T> T get(Question<T> question) {
		try {
			return question.ask();
		} catch (ReflectiveOperationException e) {
			throw new IllegalStateException(e);
		}
	}
}
