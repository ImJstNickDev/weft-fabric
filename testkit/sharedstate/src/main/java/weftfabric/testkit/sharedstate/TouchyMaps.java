/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.sharedstate;

import java.util.HashSet;
import java.util.Set;

import org.objectweb.asm.Type;
import weftfabric.testkit.sharedstate.Origin.Sources;

/** The fields that hold a map or an iterator which changes even when somebody only reads it. */
final class TouchyMaps {
	private final Recording recording;
	private final Set<FieldInfo> fields = new HashSet<>();

	TouchyMaps(Recording recording) {
		this.recording = recording;

		for (ClassInfo info : recording.classes()) {
			for (FieldInfo field : info.fields.values()) {
				if (Libraries.isIterator(Type.getType(field.descriptor()).getInternalName())) fields.add(field);
			}

			for (MethodInfo method : info.methods.values()) {
				if (method.body == null) continue;

				for (Body.Write write : method.body.writes) {
					if (isTouchy(method.body, write.value(), new HashSet<>())) fields.add(recording.field(write.owner(), write.name()));
				}
			}
		}
	}

	/** Also true for a set that is made out of such a map. */
	private static boolean isTouchy(Body body, Sources value, Set<Integer> seen) {
		for (Origin origin : value.from) {
			if (!(origin instanceof Origin.Made made) || !seen.add(made.at())) continue;
			if (isTouchy(body, body.contents.getOrDefault(made.at(), Sources.PLAIN), seen)) return true;

			for (Body.Call call : body.calls.values()) {
				if (call.name().equals("<init>") && call.arguments()[0].from.length == 1 && call.arguments()[0].from[0].equals(made)
						&& Libraries.changesWhenRead(call.owner(), call.descriptor())) return true;
			}
		}

		return false;
	}

	boolean contains(Sources value) {
		for (Origin origin : value.from) {
			if (origin instanceof Origin.Kept kept && fields.contains(recording.field(kept.owner(), kept.name()))) return true;
		}

		return false;
	}
}
