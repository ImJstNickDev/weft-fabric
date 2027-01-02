/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.sharedstate;

import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Collection;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.BiFunction;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.objectweb.asm.Handle;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import weftfabric.testkit.sharedstate.Calls.Function;
import weftfabric.testkit.sharedstate.Calls.Use;
import weftfabric.testkit.sharedstate.Origin.Sources;

/** Everything that can run when some methods are called. */
final class Walk {
	/** What is in {@code what} is changed by a library, or it is an array that gets a new element. */
	record Change(MethodInfo in, Sources what) {
	}

	/** A call where the walk ends, and why. */
	record End(MethodInfo from, MethodInfo to, Stops.Stop why) {
	}

	/** How the walk got to a method: from which other one, and in how many steps from the start. */
	private record Step(MethodInfo from, int number) {
	}

	private static final List<String> CALLED_BY_COLLECTIONS = List.of("hashCode()I", "equals(Ljava/lang/Object;)Z", "compareTo(Ljava/lang/Object;)I");

	private final Recording recording;
	private final Calls calls;
	private final Functions functions;
	private final Fits fits;
	private final TouchyMaps touchy;
	private final BiFunction<MethodInfo, MethodInfo, Stops.Stop> stops;
	private final Deque<MethodInfo> open = new ArrayDeque<>();
	private final Set<MethodInfo> waiting = new HashSet<>();
	/** Functions that the methods get from those who call them in this walk, by parameter, and what they put into fields of that, by field. */
	private final Map<Object, Set<Function>> given = new HashMap<>();
	/** The methods that were reached and can run functions in a field. */
	private final Map<FieldInfo, Set<MethodInfo>> readers = new HashMap<>();

	/** Each method that can run. */
	private final Map<MethodInfo, Step> steps = new LinkedHashMap<>();
	private final Map<MethodInfo, Set<Use>> uses = new HashMap<>();
	private final Map<MethodInfo, Set<End>> ends = new LinkedHashMap<>();
	private final Set<Change> changes = new LinkedHashSet<>();
	/** References to methods of libraries that were already followed, by the method that uses them. */
	private final Map<MethodInfo, Set<Function>> references = new HashMap<>();

	Walk(Recording recording, Calls calls, Functions functions, Collection<MethodInfo> starts, BiFunction<MethodInfo, MethodInfo, Stops.Stop> stops) {
		this.recording = recording;
		this.calls = calls;
		this.functions = functions;
		this.fits = new Fits(recording);
		this.touchy = new TouchyMaps(recording);
		this.stops = stops;
		for (MethodInfo start : starts) reach(start, null);

		while (!open.isEmpty()) {
			MethodInfo method = open.poll();
			waiting.remove(method);
			if (method.body != null) go(method);
		}
	}

	/** Returns false if somebody decided that the walk ends here. */
	private boolean reach(MethodInfo method, MethodInfo by) {
		Stops.Stop stop = by == null ? null : stops.apply(by, method);

		if (stop != null) {
			ends.computeIfAbsent(method, key -> new LinkedHashSet<>()).add(new End(by, method, stop));
			return false;
		}

		if (steps.containsKey(method)) return true;

		Step caller = by == null ? null : steps.get(by); // none if code that only runs at the start has made the function that is called
		steps.put(method, new Step(by, caller == null ? 0 : caller.number + 1));
		if (method.body != null) addReader(method);
		again(method);

		if (!method.isStatic()) {
			for (String key : CALLED_BY_COLLECTIONS) {
				MethodInfo other = recording.method(method.owner.name, key);
				if (other != null) reach(other, method);
			}
		}

		return true;
	}

	private void go(MethodInfo method) {
		for (Body.Write write : method.body.writes) {
			FieldInfo field = recording.field(write.owner(), write.name());

			if (field == null) {
				if (write.object() != null && !write.fresh()) changes.add(new Change(method, write.object())); // the field belongs to a library, like the numbers of a vector
			} else if (Functions.canHold(Type.getType(write.descriptor())) && give(field, functions(method, write.value()))) {
				readers.getOrDefault(field, Set.of()).forEach(this::again);
			}
		}

		for (Body.Store store : method.body.stores) {
			changes.add(new Change(method, store.array()));
		}

		for (Body.Call call : method.body.calls.values()) {
			String library = library(call);
			if (library != null) library(method, call.opcode(), library, call.name(), call.descriptor(), call.arguments());
			if (Libraries.isLibrary(call.owner())) continue;

			for (MethodInfo target : calls.targets(call)) use(new Use(method, target, call.arguments()), method);

			Sources[] given = Arrays.copyOfRange(call.arguments(), Math.min(1, call.arguments().length), call.arguments().length);

			for (Function function : calls.lambdas(call)) {
				if (fits.test(function.lambda, method, given)) run(function, method, given, Sources.PLAIN);
			}
		}

		for (Function function : calls.functions(method).values()) {
			if (function.lambda != null) calls.uses(function, method, new Sources[0], Sources.PLAIN).stream().filter(use -> use.by() != null && use.target() != null).forEach(use -> use(use, method));
		}
	}

	/** The class of a library that has the method, or null. A class of the game can have it from there. */
	private String library(Body.Call call) {
		if (Libraries.isLibrary(call.owner())) return call.owner();

		ClassInfo owner = recording.find(call.owner());
		return owner == null || recording.method(call.owner(), call.key()) != null ? null : recording.libraries(owner).stream().findFirst().orElse(null);
	}

	/** A call of a library can change its arguments and can run the functions in them. */
	private void library(MethodInfo method, int opcode, String owner, String name, String descriptor, Sources[] arguments) {
		boolean isStatic = opcode == Opcodes.INVOKESTATIC;
		change(method, owner, name, descriptor, isStatic, arguments);
		Sources all = Sources.PLAIN;
		for (Sources argument : arguments) all = all.with(argument);
		if (all.from.length == 0) return;

		for (int i = 0; i < arguments.length; i++) {
			boolean itself = i == 0 && !isStatic;
			String as = itself ? owner : name(Type.getArgumentTypes(descriptor)[isStatic ? i : i - 1]);

			for (Function function : functions(method, arguments[i])) {
				if (function.lambda != null) {
					boolean called = itself && function.lambda.method().equals(name + "/" + (arguments.length - 1));
					boolean runs = called ? fits.test(function.lambda, method, Arrays.copyOfRange(arguments, 1, arguments.length)) : recording.mayRun(function.lambda.type(), as);
					if (runs) run(function, method, new Sources[0], all);
				} else {
					for (MethodInfo target : itself ? itself(function.type, opcode, owner, name, descriptor) : given(function.type, as)) {
						boolean same = itself && target.key().equals(name + descriptor);
						if (!same || fits.test(target, method, arguments)) use(new Use(method, target, same ? arguments : all(arguments[i], all, target)), method);
					}
				}
			}
		}
	}

	/** What runs when this method of a library is called on an object of the game, or on something of the library that keeps such an object. */
	private Set<MethodInfo> itself(ClassInfo type, int opcode, String owner, String name, String descriptor) {
		Set<MethodInfo> found = new LinkedHashSet<>(calls.targets(Opcodes.INVOKEVIRTUAL, type.name, name + descriptor));

		for (ClassInfo info : recording.allOf(type)) {
			boolean isReplaced = opcode != Opcodes.INVOKESPECIAL && recording.method(info.name, name + descriptor) != null;
			boolean isCalled = !isReplaced && recording.isBelow(info, owner);

			for (String library : recording.libraries(info)) {
				Set<String> methods = recording.methodsOf(library);

				if (Libraries.isAsked(library, owner)) {
					found.addAll(calls.inherited(info, library));
				} else if (isCalled && methods != null && methods.contains(name)) {
					addInherited(found, info, library, Libraries.isChange(name));
				}
			}
		}

		return found;
	}

	/** What a library can call on an object of the game that it is given as something of the type {@code as}. */
	private Set<MethodInfo> given(ClassInfo type, String as) {
		if (as.equals("java/lang/Object")) return Set.of();

		Set<MethodInfo> found = new LinkedHashSet<>(calls.methods(type, as));

		for (ClassInfo info : recording.allOf(type)) {
			for (String library : recording.libraries(info)) {
				if (recording.isBelow(library, as)) addInherited(found, info, library, false);
			}
		}

		return found;
	}

	/** A library that only looks at a list never calls the methods with which everybody can change the list. */
	private void addInherited(Set<MethodInfo> found, ClassInfo info, String library, boolean changes) {
		if (Libraries.runsLater(library)) return;

		calls.inherited(info, library).stream().filter(method -> changes || !method.isPublic() || !Libraries.isChange(method.name)).forEach(found::add);
	}

	private static String name(Type type) {
		return type.getSort() == Type.ARRAY ? type.getElementType().getInternalName() : type.getInternalName();
	}

	private void change(MethodInfo method, String owner, String name, String descriptor, boolean isStatic, Sources[] arguments) {
		for (int changed : Libraries.changes(owner, name, descriptor, isStatic)) {
			if (arguments[changed].from.length > 0) changes.add(new Change(method, arguments[changed]));
		}

		if (!isStatic && touchy.contains(arguments[0])) changes.add(new Change(method, arguments[0]));
	}

	private static Sources[] all(Sources object, Sources all, MethodInfo target) {
		Sources[] arguments = new Sources[Type.getArgumentCount(target.descriptor) + 1];
		Arrays.fill(arguments, all);
		arguments[0] = object;
		return arguments;
	}

	/** {@code by} calls the lambda, or hands it to a library that calls it with something out of {@code rest}. */
	private void run(Function function, MethodInfo by, Sources[] given, Sources rest) {
		for (Use use : calls.uses(function, by, given, rest)) {
			if (use.target() != null) {
				use(use, by);
				continue;
			}

			Handle handle = function.lambda.target();

			if (references.computeIfAbsent(use.in(), key -> new HashSet<>()).add(function)) {
				library(use.in(), Calls.opcode(handle), handle.getOwner(), handle.getName(), handle.getDesc(), use.arguments());
			} else {
				change(use.in(), handle.getOwner(), handle.getName(), handle.getDesc(), handle.getTag() == Opcodes.H_INVOKESTATIC, use.arguments());
			}
		}
	}

	private Set<Function> functions(MethodInfo method, Sources value) {
		return functions.in(method, value, given, steps::containsKey);
	}

	/** Returns true if some of the functions are new there. */
	private boolean give(Object to, Set<Function> functions) {
		return !functions.isEmpty() && given.computeIfAbsent(to, key -> new LinkedHashSet<>()).addAll(functions);
	}

	/** Looks again at a method, because there are new functions that it can run. */
	private void again(MethodInfo method) {
		if (waiting.add(method)) open.add(method);
	}

	private void addReader(MethodInfo method) {
		for (Body.Call call : method.body.calls.values()) {
			for (Sources argument : call.arguments()) {
				for (Origin origin : argument.from) {
					FieldInfo field = origin instanceof Origin.Kept kept ? recording.field(kept.owner(), kept.name()) : null;
					if (field != null && Functions.canHold(Type.getType(field.descriptor()))) readers.computeIfAbsent(field, key -> new LinkedHashSet<>()).add(method);
				}
			}
		}
	}

	private void use(Use use, MethodInfo by) {
		MethodInfo target = use.target();
		uses.computeIfAbsent(target, key -> new LinkedHashSet<>()).add(use);
		if (!reach(target, by)) return;

		Sources last = Sources.PLAIN;
		Set<Function> functions = Set.of();

		for (int i = 0; i < use.arguments().length; i++) {
			if (use.arguments()[i].from.length == 0 || !Functions.canHold(target.parameter(i))) continue;

			if (use.arguments()[i] != last) functions = functions(use.in(), use.arguments()[i]);
			if (give(new Functions.Parameter(target, i), functions)) again(target);
			last = use.arguments()[i];
		}
	}

	Set<MethodInfo> reached() {
		return steps.keySet();
	}

	Set<Change> changes() {
		return changes;
	}

	Set<Use> uses(MethodInfo method) {
		return uses.getOrDefault(method, Set.of());
	}

	/** Everybody who can run the method. For a lambda that nobody seems to run this is who made it. */
	Set<MethodInfo> callers(MethodInfo method) {
		Set<MethodInfo> callers = uses(method).stream().filter(use -> use.by() == null).map(Use::in).collect(Collectors.toSet());
		return callers.isEmpty() ? uses(method).stream().map(Use::in).collect(Collectors.toSet()) : callers;
	}

	/** Everything that this call can run itself: methods, lambdas, and what a library finds in the arguments. */
	Set<MethodInfo> targets(MethodInfo method, Body.Call call) {
		Set<MethodInfo> found = new LinkedHashSet<>();

		if (!Libraries.isLibrary(call.owner())) {
			found.addAll(calls.targets(call));
			for (Function function : calls.lambdas(call)) addTargets(found, function, method);
		}

		String library = library(call);
		if (library == null) return found;

		for (int i = 0; i < call.arguments().length; i++) {
			for (Function function : functions(method, call.arguments()[i])) {
				if (function.lambda != null) {
					addTargets(found, function, method);
				} else if (i == 0 && !call.isStatic()) {
					found.addAll(itself(function.type, call.opcode(), library, call.name(), call.descriptor()));
				} else {
					found.addAll(given(function.type, name(Type.getArgumentTypes(call.descriptor())[call.isStatic() ? i : i - 1])));
				}
			}
		}

		return found;
	}

	private void addTargets(Set<MethodInfo> found, Function function, MethodInfo by) {
		calls.uses(function, by, new Sources[0], Sources.PLAIN).stream().map(Use::target).filter(Objects::nonNull).forEach(found::add);
	}

	/** Whether the walk has found something that can be behind this call of a function. */
	boolean knowsFunctions(MethodInfo method, Body.Call call) {
		return !functions(method, call.arguments()[0]).isEmpty();
	}

	/** All calls where the walk ended. */
	Stream<End> ends() {
		return ends.values().stream().flatMap(Set::stream);
	}

	/** Whether the method is only called where somebody has read that this never happens. */
	boolean isNeverCalled(MethodInfo method) {
		return !steps.containsKey(method) && ends.getOrDefault(method, Set.of()).stream().allMatch(end -> end.why.isNever());
	}

	/** How many calls lead to the method. */
	int distance(MethodInfo method) {
		return steps.get(method).number;
	}

	/** The way from a start to the method. */
	List<MethodInfo> path(MethodInfo method) {
		MethodInfo[] path = new MethodInfo[distance(method) + 1];
		MethodInfo step = method;

		for (int i = path.length - 1; i >= 0; i--) {
			path[i] = step;
			step = steps.get(step).from;
		}

		return List.of(path);
	}
}
