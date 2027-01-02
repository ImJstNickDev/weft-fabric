/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.sharedstate;

import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import weftfabric.testkit.sharedstate.Origin.Sources;

/**
 * Tells whether a lambda or an object can be meant by a call. A helper of the game like "all of these conditions" is used for conditions on entities and on
 * items; the condition for entities cannot be the one that is asked about an item.
 */
final class Fits {
	private final Recording recording;
	private final Map<String, Set<ClassInfo>> objects = new HashMap<>();

	Fits(Recording recording) {
		this.recording = recording;
	}

	boolean test(Body.Lambda lambda, MethodInfo caller, Sources[] given) {
		return test(lambda.takes(), caller, given);
	}

	/** @param arguments of the call, with the object itself as the first one */
	boolean test(MethodInfo target, MethodInfo caller, Sources[] arguments) {
		return test(takes(target), caller, Arrays.copyOfRange(arguments, 1, arguments.length));
	}

	private boolean test(Type[] takes, MethodInfo caller, Sources[] given) {
		for (int i = 0; i < given.length && i < takes.length; i++) {
			Set<ClassInfo> wanted = objects(takes[i]);
			if (wanted != null && given[i].from.length > 0 && !fits(wanted, caller, given[i])) return false;
		}

		return true;
	}

	/** Where an interface leaves the types open, Java adds a method that takes anything and only calls the real one. */
	private static Type[] takes(MethodInfo method) {
		Type[] types = Type.getArgumentTypes(method.descriptor);
		if ((method.access & Opcodes.ACC_BRIDGE) == 0 || method.body == null) return types;

		return method.body.calls.values().stream().filter(call -> call.name().equals(method.name) && call.arguments().length == types.length + 1).findFirst()
				.map(call -> Type.getArgumentTypes(call.descriptor())).orElse(types);
	}

	private boolean fits(Set<ClassInfo> wanted, MethodInfo caller, Sources given) {
		for (Origin origin : given.from) {
			Set<ClassInfo> possible = objects(type(caller, origin));
			if (possible == null || possible.stream().anyMatch(wanted::contains)) return true;
		}

		return false;
	}

	/** The type that the value was declared with, or null if that says nothing. */
	private Type type(MethodInfo method, Origin origin) {
		return switch (origin) {
		case Origin.Parameter parameter -> method.parameter(parameter.number());
		case Origin.Answer answer -> Type.getReturnType(method.body.calls.get(answer.at()).descriptor());
		case Origin.Kept kept -> {
			FieldInfo field = recording.field(kept.owner(), kept.name());
			yield field == null ? null : Type.getType(field.descriptor());
		}
		default -> null;
		};
	}

	/** Every class that an object of this type can have, or null if it can be anything or something of a library. */
	private Set<ClassInfo> objects(Type type) {
		while (type != null && type.getSort() == Type.ARRAY) type = type.getElementType();
		if (type == null || type.getSort() != Type.OBJECT || recording.find(type.getInternalName()) == null) return null;

		return objects.computeIfAbsent(type.getInternalName(), name -> {
			Set<ClassInfo> all = new HashSet<>(recording.allBelow(name));
			all.add(recording.find(name));
			return all;
		});
	}
}
