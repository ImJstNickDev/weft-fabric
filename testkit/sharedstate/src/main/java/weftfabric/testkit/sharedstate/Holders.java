/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.sharedstate;

import java.util.ArrayDeque;
import java.util.Collection;
import java.util.Deque;
import java.util.HashSet;
import java.util.Set;
import java.util.function.Predicate;

/**
 * Finds the classes whose objects more than one area can reach: everything that a static field, a level or the server holds, and what is held by that.
 * The search ends at an entity, a block entity or a chunk, because these belong to one area.
 */
final class Holders {
	private final Recording recording;
	private final HeldTypes held;
	private final Predicate<FieldInfo> constants;
	private final Set<ClassInfo> owners = new HashSet<>();
	private final Set<ClassInfo> shared = new HashSet<>();
	/** The shared classes with everything above them, because an object also has the fields that those declare. */
	private final Set<ClassInfo> parts = new HashSet<>();
	private final Deque<ClassInfo> open = new ArrayDeque<>();
	/** The interfaces of the game and the mods that stand in shared fields. */
	private final Set<String> interfaces = new HashSet<>();
	private final Set<Calls.Function> functions = new HashSet<>();

	/** @param constants static fields of which somebody has read that they hold nothing that changes, whatever their type would allow */
	Holders(Recording recording, HeldTypes held, Collection<ClassInfo> owners, Collection<ClassInfo> starts, Predicate<FieldInfo> constants) {
		this.recording = recording;
		this.held = held;
		this.constants = constants;

		for (ClassInfo owner : owners) {
			this.owners.add(owner);
			this.owners.addAll(recording.allBelow(owner.name));
		}

		starts.forEach(this::share);

		for (ClassInfo info : recording.classes()) {
			for (FieldInfo field : info.fields.values()) {
				if (field.isStatic()) share(field);
			}
		}

		while (!open.isEmpty()) {
			for (ClassInfo above : recording.allAbove(open.poll().name)) {
				for (FieldInfo field : above.fields.values()) {
					if (!field.isStatic()) share(field);
				}
			}
		}
	}

	private void share(FieldInfo field) {
		if (constants.test(field)) return;

		held.by(field).forEach(this::share);
		interfaces.addAll(held.declared(field));
		functions.addAll(held.functions(field));
	}

	private void share(ClassInfo type) {
		if (owners.contains(type) || !shared.add(type)) return;

		parts.addAll(recording.allAbove(type.name));
		open.add(type);
	}

	/** Whether more than one area can reach an object that has the fields of this class. */
	boolean isShared(ClassInfo info) {
		return parts.contains(info);
	}

	/** Whether something that more than one area can reach can hold this lambda. */
	boolean isShared(Calls.Function lambda) {
		return Libraries.isLibrary(lambda.lambda.type()) ? functions.contains(lambda) : interfaces.contains(lambda.lambda.type());
	}
}
