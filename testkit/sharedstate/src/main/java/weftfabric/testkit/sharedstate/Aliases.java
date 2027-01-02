/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.sharedstate;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

import weftfabric.testkit.sharedstate.Origin.Sources;

/**
 * Finds out which other fields hold the same list, map or array as a field. A list looks as if it belonged to one entity, but when the entity was made it
 * got the list out of a static field, like everybody else.
 */
final class Aliases {
	/** A value in a method, for example one that it puts into a field. */
	private record Value(MethodInfo method, Sources value) {
	}

	/** A method calls another one with these arguments. */
	private record Caller(MethodInfo method, Body.Call call) {
	}

	private record Place(MethodInfo method, Origin origin) {
	}

	/** A field of this type can have everything in it. What that is says nothing about the list that somebody takes out. */
	private static final String ANYTHING = "Ljava/lang/Object;";

	private final Recording recording;
	private final Calls calls;
	private final Predicate<FieldInfo> hasContent;
	private final Predicate<FieldInfo> isOwn;
	private final Map<FieldInfo, List<Value>> values = new HashMap<>();
	/** By name and parameters of the method that is called. */
	private final Map<String, List<Caller>> callers = new HashMap<>();
	/** What lambdas keep, by the method with their code. */
	private final Map<MethodInfo, List<Calls.Use>> makers = new HashMap<>();
	private final Map<FieldInfo, Set<FieldInfo>> known = new HashMap<>();

	/**
	 * @param hasContent whether what is in the field can change without a new value for the field
	 * @param isOwn whether somebody has read that what is in the field always belongs to one area, so that it does not matter where it comes from
	 */
	Aliases(Recording recording, Calls calls, Predicate<FieldInfo> hasContent, Predicate<FieldInfo> isOwn) {
		this.recording = recording;
		this.calls = calls;
		this.hasContent = hasContent;
		this.isOwn = isOwn;

		for (ClassInfo info : recording.classes()) {
			for (MethodInfo method : info.methods.values()) {
				if (method.body != null) read(method);
			}
		}
	}

	private void read(MethodInfo method) {
		for (Body.Write write : method.body.writes) {
			FieldInfo field = write.value().from.length > 0 ? recording.field(write.owner(), write.name()) : null;
			if (field != null && hasContent.test(field)) values.computeIfAbsent(field, key -> new ArrayList<>()).add(new Value(method, write.value()));
		}

		for (Body.Call call : method.body.calls.values()) {
			if (!Libraries.isLibrary(call.owner())) callers.computeIfAbsent(call.key(), key -> new ArrayList<>()).add(new Caller(method, call));
		}

		for (Calls.Function function : calls.functions(method).values()) {
			if (function.lambda == null || Libraries.isLibrary(function.lambda.target().getOwner())) continue;

			for (Calls.Use use : calls.uses(function, method, new Sources[0], Sources.PLAIN)) {
				if (use.by() != null) makers.computeIfAbsent(use.target(), key -> new ArrayList<>()).add(use);
			}
		}
	}

	/** All other fields that what is in this field can come from, through the code of everybody. */
	Set<FieldInfo> of(FieldInfo field) {
		if (isEnd(field)) return Set.of();

		return known.computeIfAbsent(field, key -> {
			Set<FieldInfo> found = new LinkedHashSet<>(Set.of(field));
			Set<Place> seen = new HashSet<>();
			List<FieldInfo> open = new ArrayList<>(found);

			while (!open.isEmpty()) {
				for (Value value : values.getOrDefault(open.removeLast(), List.of())) go(value.method, value.value, found, open, seen);
			}

			found.remove(field);
			return found;
		});
	}

	private boolean isEnd(FieldInfo field) {
		return field.descriptor().equals(ANYTHING) || isOwn.test(field);
	}

	private void go(MethodInfo method, Sources value, Set<FieldInfo> found, List<FieldInfo> open, Set<Place> seen) {
		for (Origin origin : value.from) {
			if (!seen.add(new Place(method, origin))) continue;

			switch (origin) {
			case Origin.Kept kept -> {
				FieldInfo field = recording.field(kept.owner(), kept.name());
				if (field != null && hasContent.test(field) && found.add(field) && !isEnd(field)) open.add(field);
			}
			case Origin.Parameter parameter -> {
				for (Calls.Use use : makers.getOrDefault(method, List.of())) go(use.in(), use.arguments()[parameter.number()], found, open, seen);

				for (Caller caller : callers.getOrDefault(method.key(), List.of())) {
					if (calls.targets(caller.call).contains(method)) go(caller.method, caller.call.arguments()[parameter.number()], found, open, seen);
				}
			}
			case Origin.Answer answer -> {
				Body.Call call = method.body.calls.get(answer.at());

				for (MethodInfo target : calls.targets(call)) {
					if (target.body != null) goBack(target, method, call, found, open, seen);
				}
			}
			case Origin.Inside inside -> go(method, method.body.contents.getOrDefault(inside.at(), Sources.PLAIN), found, open, seen);
			case Origin.Function function -> {
				for (MethodInfo target : calls.answering(method, function)) go(target, target.body.returned, found, open, seen);
			}
			case Origin.Made made -> {
			}
			}
		}
	}

	/** A method that returns what it was given returns it to the same caller. */
	private void goBack(MethodInfo target, MethodInfo method, Body.Call call, Set<FieldInfo> found, List<FieldInfo> open, Set<Place> seen) {
		for (Origin returned : target.body.returned.from) {
			if (!(returned instanceof Origin.Parameter parameter)) {
				go(target, new Sources(1, returned), found, open, seen);
			} else if (parameter.number() < call.arguments().length) {
				go(method, call.arguments()[parameter.number()], found, open, seen);
			}
		}
	}
}
