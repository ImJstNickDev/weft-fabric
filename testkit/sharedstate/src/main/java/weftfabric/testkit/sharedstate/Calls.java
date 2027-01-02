/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.sharedstate;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.objectweb.asm.Handle;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import weftfabric.testkit.sharedstate.Origin.Sources;

/** Where a call can lead: to every class that the object can have, and to lambdas. */
final class Calls {
	/** Something that a library can call and that was made in {@code in}: a lambda, or an object of {@code type} or a class below it. */
	static final class Function {
		final MethodInfo in;
		final Body.Lambda lambda;
		final ClassInfo type;

		private Function(MethodInfo in, Body.Lambda lambda, ClassInfo type) {
			this.in = in;
			this.lambda = lambda;
			this.type = type;
		}

		@Override
		public int hashCode() {
			return lambda == null ? type.hashCode() : 31 * in.hashCode() + lambda.at();
		}

		@Override
		public boolean equals(Object other) {
			return this == other;
		}
	}

	/**
	 * A call in the method {@code in} with its arguments. The object itself is the first one if there is one. {@code by} is the lambda that gives these
	 * arguments to its code because it keeps them, or null.
	 */
	record Use(MethodInfo in, MethodInfo target, Sources[] arguments, Function by) {
		Use(MethodInfo in, MethodInfo target, Sources[] arguments) {
			this(in, target, arguments, null);
		}
	}

	private static final Pattern NOT_FOR_LIBRARIES = Pattern.compile("(method|comp)_\\d+|.*\\$.*");

	private final Recording recording;
	private final Map<String, Set<MethodInfo>> known = new HashMap<>();
	/** Lambdas by the interface of the game or of a mod that they implement. */
	private final Map<String, List<Function>> lambdas = new HashMap<>();
	private final Map<String, List<Function>> lambdasOf = new HashMap<>();
	private final Map<MethodInfo, Map<Integer, Function>> functions = new HashMap<>();
	private final Map<String, Optional<Function>> objects = new HashMap<>();
	private final Map<String, Set<MethodInfo>> methodsAs = new HashMap<>();

	Calls(Recording recording) {
		this.recording = recording;

		for (ClassInfo info : recording.classes()) {
			for (MethodInfo method : info.methods.values()) {
				if (method.body != null) addFunctions(method);
			}
		}
	}

	private void addFunctions(MethodInfo method) {
		Map<Integer, Function> made = new HashMap<>(4);

		method.body.lambdas.forEach((at, lambda) -> {
			Function function = new Function(method, lambda, null);
			made.put(at, function);
			if (!Libraries.isLibrary(lambda.type())) lambdas.computeIfAbsent(lambda.type() + "." + lambda.method(), key -> new ArrayList<>()).add(function);
		});
		method.body.made.forEach((at, type) -> {
			if (object(type) != null) made.put(at, object(type));
		});

		if (!made.isEmpty()) functions.put(method, made);
	}

	/** An object of this class that comes from somewhere, or null if libraries cannot call such an object. */
	Function object(String type) {
		return objects.computeIfAbsent(type, name -> {
			ClassInfo info = recording.find(name);
			return Optional.ofNullable(info != null && !recording.libraries(info).isEmpty() ? new Function(null, null, info) : null);
		}).orElse(null);
	}

	/** Lambdas and objects that a library can call, by the instruction that makes them. */
	Map<Integer, Function> functions(MethodInfo method) {
		return functions.getOrDefault(method, Map.of());
	}

	Set<MethodInfo> targets(int opcode, String owner, String key) {
		return known.computeIfAbsent(opcode + owner + "." + key, name -> recording.targets(opcode, owner, key));
	}

	Set<MethodInfo> targets(Body.Call call) {
		return targets(call.opcode(), call.owner(), call.key());
	}

	/** Lambdas that can be the object of this call because they have its type. */
	List<Function> lambdas(Body.Call call) {
		if (call.opcode() != Opcodes.INVOKEINTERFACE) return List.of();

		String method = call.name() + "/" + (call.arguments().length - 1);

		return lambdasOf.computeIfAbsent(call.owner() + "." + method, name -> {
			List<Function> found = new ArrayList<>(lambdas.getOrDefault(name, List.of()));

			for (ClassInfo below : recording.allBelow(call.owner())) {
				found.addAll(lambdas.getOrDefault(below.name + "." + method, List.of()));
			}

			return found;
		});
	}

	/**
	 * Every method that a library can call on an object of this class, or of one below it, when it gets the object as something of the type {@code as}.
	 */
	Set<MethodInfo> methods(ClassInfo type, String as) {
		return methodsAs.computeIfAbsent(type.name + " " + as, key -> {
			Set<MethodInfo> found = new LinkedHashSet<>();

			for (ClassInfo info : recording.allOf(type)) {
				if (recording.isBelow(info, as)) addMethods(found, info, as);
			}

			return found;
		});
	}

	/**
	 * Every method that the code of a library can run when one of its own methods is called on an object of this class: those that take the place of one of
	 * the library, for example {@code initialValue} of a {@code ThreadLocal}.
	 */
	Set<MethodInfo> inherited(ClassInfo info, String library) {
		return methodsAs.computeIfAbsent(info.name + " of " + library, key -> {
			Set<MethodInfo> found = new LinkedHashSet<>();
			addMethods(found, info, library);
			return found;
		});
	}

	/** In the game, methods that a library does not know have a number as their name. */
	private void addMethods(Set<MethodInfo> found, ClassInfo info, String library) {
		Set<String> names = recording.methodsOf(library);

		for (ClassInfo above : recording.allAbove(info.name)) {
			for (MethodInfo method : above.methods.values()) {
				boolean known = names == null ? !NOT_FOR_LIBRARIES.matcher(method.name).matches() : names.contains(method.name);
				if (known && method.isOpen()) found.add(recording.method(info.name, method.key()));
			}
		}
	}

	/**
	 * How the code behind a lambda is called: once in the method that made it, with what the lambda keeps, and once in {@code by}, with what it is given
	 * there. A reference to a method of a library becomes a call without target.
	 */
	List<Use> uses(Function function, MethodInfo by, Sources[] given, Sources rest) {
		Handle handle = function.lambda.target();
		int first = handle.getTag() == Opcodes.H_NEWINVOKESPECIAL ? 1 : 0;
		Sources[] kept = function.lambda.kept();
		Sources[] early = new Sources[first + kept.length];
		Arrays.fill(early, Sources.PLAIN);
		Sources[] late = Arrays.copyOf(early, Math.max(early.length + given.length, Type.getArgumentCount(handle.getDesc()) + (opcode(handle) == Opcodes.INVOKESTATIC ? 0 : 1)));
		System.arraycopy(kept, 0, early, first, kept.length);
		Arrays.fill(late, early.length, late.length, rest);
		System.arraycopy(given, 0, late, early.length, given.length);
		early = Arrays.copyOf(early, late.length);
		Arrays.fill(early, first + kept.length, early.length, Sources.PLAIN);

		List<Use> uses = new ArrayList<>(2);

		if (Libraries.isLibrary(handle.getOwner())) {
			uses.add(new Use(function.in, null, early, function));
			uses.add(new Use(by, null, late));
		} else {
			for (MethodInfo target : targets(opcode(handle), handle.getOwner(), handle.getName() + handle.getDesc())) {
				uses.add(new Use(function.in, target, early, function));
				uses.add(new Use(by, target, late));
			}
		}

		return uses;
	}

	/** The methods with the code of a lambda, for those who want to know what it returns. */
	Set<MethodInfo> answering(MethodInfo in, Origin.Function lambda) {
		Handle handle = in.body.lambdas.get(lambda.at()).target();
		if (Libraries.isLibrary(handle.getOwner())) return Set.of();

		return targets(opcode(handle), handle.getOwner(), handle.getName() + handle.getDesc()).stream().filter(method -> method.body != null).collect(Collectors.toSet());
	}

	static int opcode(Handle handle) {
		return switch (handle.getTag()) {
		case Opcodes.H_INVOKESTATIC -> Opcodes.INVOKESTATIC;
		case Opcodes.H_INVOKEVIRTUAL -> Opcodes.INVOKEVIRTUAL;
		case Opcodes.H_INVOKEINTERFACE -> Opcodes.INVOKEINTERFACE;
		default -> Opcodes.INVOKESPECIAL;
		};
	}
}
