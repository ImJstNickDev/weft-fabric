/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.sharedstate;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Predicate;

import org.objectweb.asm.Type;
import weftfabric.testkit.sharedstate.Calls.Function;
import weftfabric.testkit.sharedstate.Origin.Sources;

/**
 * Finds out which functions can be in a value whose type says nothing about it, for example in a field with a {@code Supplier} that a mod sets when the
 * server starts. For this it follows functions through fields, parameters and answers of all methods.
 */
final class Functions {
	/** What can be in a field, a parameter or an answer, and where it goes from there. */
	private static final class Place {
		final Set<Function> functions = new HashSet<>(2);
		final List<Function> notPassedOn = new ArrayList<>(0);
		final Set<Place> next = new HashSet<>(2);
	}

	/** A parameter of a method that can have functions in it. */
	record Parameter(MethodInfo method, int number) {
	}

	private final Recording recording;
	private final Calls calls;
	/** By field, parameter or method. */
	private final Map<Object, Place> places = new HashMap<>();
	private final Deque<Place> open = new ArrayDeque<>();

	Functions(Recording recording, Calls calls) {
		this.recording = recording;
		this.calls = calls;

		for (ClassInfo info : recording.classes()) {
			for (MethodInfo method : info.methods.values()) {
				if (method.body != null) follow(method);
			}
		}

		while (!open.isEmpty()) {
			Place place = open.poll();
			List<Function> news = List.copyOf(place.notPassedOn);
			place.notPassedOn.clear();
			for (Place next : place.next) news.forEach(function -> add(next, function));
		}
	}

	/**
	 * Every function that can be in the value, or in what the value contains.
	 *
	 * @param given what the callers that matter put into the parameters of the method, and into fields
	 * @param isKnown whether {@code given} has all callers of a method that matter
	 */
	Set<Function> in(MethodInfo method, Sources value, Map<Object, Set<Function>> given, Predicate<MethodInfo> isKnown) {
		Set<Function> found = new LinkedHashSet<>();

		look(method, value, found::add, from -> {
			found.addAll(given.getOrDefault(from, Set.of()));
			boolean isGiven = from instanceof Parameter parameter && isKnown.test(parameter.method());
			if (!isGiven && places.containsKey(from)) found.addAll(places.get(from).functions);
		}, new HashSet<>());

		return found;
	}

	Set<Function> in(FieldInfo field) {
		Place place = places.get(field);
		return place == null ? Set.of() : place.functions;
	}

	private void follow(MethodInfo method) {
		Body body = method.body;
		if (canHold(Type.getReturnType(method.descriptor))) flow(method, body.returned, method);

		for (Body.Write write : body.writes) {
			FieldInfo field = canHold(Type.getType(write.descriptor())) ? recording.field(write.owner(), write.name()) : null;
			if (field != null) flow(method, write.value(), field);
		}

		for (Body.Store store : body.stores) {
			flowInto(method, store.value(), store.array());
		}

		for (Body.Call call : body.calls.values()) {
			int first = call.isStatic() ? 0 : 1;

			for (int i = first; i < call.arguments().length; i++) {
				if (call.arguments()[i].from.length == 0) continue;

				if (Libraries.isLibrary(call.owner())) {
					if (i > 0 && !Libraries.neverChanges(call.owner())) flowInto(method, call.arguments()[i], call.arguments()[0]);
				} else if (canHold(Type.getArgumentTypes(call.descriptor())[i - first])) {
					for (MethodInfo target : calls.targets(call)) flow(method, call.arguments()[i], new Parameter(target, i));
				}
			}
		}

		for (Function function : calls.functions(method).values()) {
			if (function.lambda == null || Libraries.isLibrary(function.lambda.target().getOwner())) continue;

			for (Calls.Use use : calls.uses(function, method, new Sources[0], Sources.PLAIN)) {
				for (int i = 0; i < use.arguments().length; i++) {
					if (canHold(use.target().parameter(i))) flow(method, use.arguments()[i], new Parameter(use.target(), i));
				}
			}
		}
	}

	/** Whether the type leaves open what it is. With a class of the game or a mod it is clear which methods can run. */
	static boolean canHold(Type type) {
		while (type.getSort() == Type.ARRAY) type = type.getElementType();
		return type.getSort() == Type.OBJECT && Libraries.canRunFunctions(type.getInternalName());
	}

	private void flowInto(MethodInfo method, Sources value, Sources container) {
		for (Origin origin : container.from) {
			Object to = key(method, origin);
			if (to != null) flow(method, value, to);
		}
	}

	private void flow(MethodInfo method, Sources value, Object to) {
		look(method, value, function -> add(place(to), function), from -> {
			if (!from.equals(to) && place(from).next.add(place(to))) place(from).functions.forEach(function -> add(place(to), function));
		}, new HashSet<>());
	}

	/** Tells which functions are in the value and which fields, parameters and answers it can come from. */
	private void look(MethodInfo method, Sources value, Consumer<Function> functions, Consumer<Object> from, Set<Integer> seen) {
		for (Origin origin : value.from) {
			switch (origin) {
			case Origin.Function function -> functions.accept(calls.functions(method).get(function.at()));
			case Origin.Made made -> lookInside(method, made.at(), functions, from, seen);
			case Origin.Inside inside -> lookInside(method, inside.at(), functions, from, seen);
			case Origin.Answer answer -> {
				Body.Call call = method.body.calls.get(answer.at());
				look(Type.getReturnType(call.descriptor()), functions, () -> calls.targets(call).forEach(from));
			}
			case Origin.Parameter parameter -> look(method.parameter(parameter.number()), functions, () -> from.accept(new Parameter(method, parameter.number())));
			case Origin.Kept kept -> {
				FieldInfo field = recording.field(kept.owner(), kept.name());
				if (field != null) look(Type.getType(field.descriptor()), functions, () -> from.accept(field));
			}
			}
		}
	}

	private void lookInside(MethodInfo method, int at, Consumer<Function> functions, Consumer<Object> from, Set<Integer> seen) {
		if (!seen.add(at)) return;

		Function object = calls.functions(method).get(at);
		if (object != null) functions.accept(object);
		look(method, method.body.contents.getOrDefault(at, Sources.PLAIN), functions, from, seen);
	}

	/** If the type is a class of the game or a mod, it says itself what can be called. */
	private void look(Type type, Consumer<Function> functions, Runnable otherwise) {
		if (canHold(type)) {
			otherwise.run();
		} else if (type.getSort() == Type.OBJECT) {
			Function object = calls.object(type.getInternalName());
			if (object != null) functions.accept(object);
		}
	}

	private Object key(MethodInfo method, Origin origin) {
		return switch (origin) {
		case Origin.Parameter parameter when canHold(method.parameter(parameter.number())) -> new Parameter(method, parameter.number());
		case Origin.Kept kept -> {
			FieldInfo field = recording.field(kept.owner(), kept.name());
			yield field != null && canHold(Type.getType(field.descriptor())) ? field : null;
		}
		default -> null;
		};
	}

	private Place place(Object key) {
		return places.computeIfAbsent(key, k -> new Place());
	}

	private void add(Place place, Function function) {
		if (place.functions.add(function)) {
			if (place.notPassedOn.isEmpty()) open.add(place);
			place.notPassedOn.add(function);
		}
	}
}
