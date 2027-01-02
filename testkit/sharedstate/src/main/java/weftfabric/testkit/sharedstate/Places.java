/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.sharedstate;

import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

import weftfabric.testkit.sharedstate.Calls.Use;
import weftfabric.testkit.sharedstate.Origin.Sources;

/** Goes back from an object that is changed to the fields that it was taken from, through all methods of a walk. */
final class Places {
	private record Place(MethodInfo method, Origin origin) {
	}

	private final Recording recording;
	private final Calls calls;
	private final Walk walk;
	private final Map<Place, Set<FieldInfo>> known = new HashMap<>();

	Places(Recording recording, Calls calls, Walk walk) {
		this.recording = recording;
		this.calls = calls;
		this.walk = walk;
	}

	/** The fields that hold the object, or hold a list or a map with it. */
	Set<FieldInfo> of(MethodInfo method, Sources object) {
		Set<FieldInfo> found = new LinkedHashSet<>();
		for (Origin origin : object.from) found.addAll(known.computeIfAbsent(new Place(method, origin), place -> search(place)));
		return found;
	}

	private Set<FieldInfo> search(Place start) {
		Set<FieldInfo> found = new LinkedHashSet<>();
		go(start.method, new Sources(1, start.origin), found, new HashSet<>());
		return found;
	}

	private void go(MethodInfo method, Sources value, Set<FieldInfo> found, Set<Place> seen) {
		for (Origin origin : value.from) {
			if (!seen.add(new Place(method, origin))) continue;

			switch (origin) {
			case Origin.Kept kept -> {
				FieldInfo field = recording.field(kept.owner(), kept.name());
				if (field != null) found.add(field);
			}
			case Origin.Parameter parameter -> {
				for (Use use : walk.uses(method)) go(use.in(), use.arguments()[parameter.number()], found, seen);
			}
			case Origin.Answer answer -> {
				Body.Call call = method.body.calls.get(answer.at());

				for (MethodInfo target : calls.targets(call)) {
					if (target.body == null || walk.isNeverCalled(target)) continue;

					for (Origin returned : target.body.returned.from) {
						if (returned instanceof Origin.Parameter parameter) {
							if (parameter.number() < call.arguments().length) go(method, call.arguments()[parameter.number()], found, seen);
						} else {
							go(target, new Sources(1, returned), found, seen);
						}
					}
				}
			}
			case Origin.Inside inside -> go(method, method.body.contents.getOrDefault(inside.at(), Sources.PLAIN), found, seen);
			default -> {
			}
			}
		}
	}
}
