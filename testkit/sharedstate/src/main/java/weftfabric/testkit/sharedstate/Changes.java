/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.sharedstate;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

import org.objectweb.asm.Type;
import weftfabric.testkit.sharedstate.Calls.Use;
import weftfabric.testkit.sharedstate.Origin.Sources;

/** Every field that a walk changes: the fields that get a new value, and those where something in the collection or array behind them changes. */
final class Changes {
	/** Something that a method made and a lambda keeps and changes. Either the method ran before the walk, or the lambda can be in something shared. */
	record Captured(MethodInfo in, int at) {
	}

	private record Place(MethodInfo method, Origin origin) {
	}

	private final Recording recording;
	private final Calls calls;
	private final Walk walk;
	private final Holders holders;
	private final Aliases aliases;
	private final Map<FieldInfo, Set<MethodInfo>> writers = new LinkedHashMap<>();
	private final Map<Captured, Set<MethodInfo>> captured = new LinkedHashMap<>();

	/** @param isOwn whether somebody has read that what is in the field always belongs to one area */
	Changes(Recording recording, Calls calls, Walk walk, Holders holders, Predicate<FieldInfo> isOwn) {
		this.recording = recording;
		this.calls = calls;
		this.walk = walk;
		this.holders = holders;
		this.aliases = new Aliases(recording, calls, this::hasContent, isOwn);

		for (MethodInfo method : walk.reached()) {
			if (method.body == null) continue;

			for (Body.Write write : method.body.writes) {
				FieldInfo field = recording.field(write.owner(), write.name());
				if (field != null && !write.fresh() && !isOwnStart(method, field, write)) add(field, method);
			}
		}

		for (Walk.Change change : walk.changes()) {
			follow(change.in(), change.what(), change.in(), new HashSet<>(), false);
		}
	}

	/** Whether a constructor fills its own object, or a class its own static fields. */
	private static boolean isOwnStart(MethodInfo method, FieldInfo field, Body.Write write) {
		if (field.isStatic()) return method.name.equals("<clinit>") && method.owner == field.owner();

		return method.name.equals("<init>") && write.object().from.length == 1 && write.object().from[0].equals(new Origin.Parameter(0));
	}

	private void add(FieldInfo field, MethodInfo writer) {
		writers.computeIfAbsent(field, key -> new HashSet<>()).add(writer);
	}

	/**
	 * Goes back from a changed value to the field that it was taken from.
	 *
	 * @param isKept whether a shared lambda keeps the value
	 */
	private void follow(MethodInfo method, Sources value, MethodInfo writer, Set<Place> seen, boolean isKept) {
		for (Origin origin : value.from) {
			if (!seen.add(new Place(method, origin))) continue;

			switch (origin) {
			case Origin.Kept kept -> {
				FieldInfo field = recording.field(kept.owner(), kept.name());

				if (field != null && hasContent(field)) {
					add(field, writer);
					add(field, method);
					for (FieldInfo other : aliases.of(field)) add(other, writer);
				}
			}
			case Origin.Parameter parameter -> {
				for (Use use : walk.uses(method)) {
					follow(use.in(), use.arguments()[parameter.number()], writer, seen, isKept || use.by() != null && holders.isShared(use.by()));
				}
			}
			case Origin.Answer answer -> {
				Body.Call call = method.body.calls.get(answer.at());

				for (MethodInfo target : calls.targets(call)) {
					if (target.body != null && !walk.isNeverCalled(target)) followAnswer(target, method, call, writer, seen, isKept);
				}
			}
			case Origin.Inside inside -> follow(method, method.body.contents.getOrDefault(inside.at(), Sources.PLAIN), writer, seen, isKept);
			case Origin.Made made -> {
				if (isKept || !walk.reached().contains(method)) captured.computeIfAbsent(new Captured(method, made.at()), key -> new HashSet<>()).add(writer);
			}
			case Origin.Function function -> {
				for (MethodInfo target : calls.answering(method, function)) follow(target, target.body.returned, writer, seen, isKept);
			}
			}
		}
	}

	/** Whether what is in this field can change without a change of a field that is known: what is in an object of the game or a mod are the fields of its class. */
	private boolean hasContent(FieldInfo field) {
		String type = Type.getType(field.descriptor()).getInternalName();
		return Libraries.isLibrary(type) ? Libraries.hasContent(type) : recording.find(type) != null && recording.extendsLibrary(recording.find(type));
	}

	private void followAnswer(MethodInfo target, MethodInfo method, Body.Call call, MethodInfo writer, Set<Place> seen, boolean isKept) {
		for (Origin origin : target.body.returned.from) {
			if (origin instanceof Origin.Parameter parameter) {
				if (parameter.number() < call.arguments().length) follow(method, call.arguments()[parameter.number()], writer, seen, isKept);
			} else {
				follow(target, new Sources(1, origin), writer, seen, isKept);
			}
		}
	}

	/** The fields with all methods that change them. */
	Map<FieldInfo, Set<MethodInfo>> writers() {
		return writers;
	}

	Map<Captured, Set<MethodInfo>> captured() {
		return captured;
	}
}
