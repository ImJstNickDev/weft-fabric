/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.areas;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The entities that an area brings into its level in one round. Nobody else can bring the same one: an entity goes from one
 * area to another only while all stand. So two areas with the same UUID mean that an entity was doubled.
 */
final class Newcomers {
	private final List<UUID> ids = new ArrayList<>();

	/** Also for one that the level refuses because it already has it. */
	void add(UUID id) {
		ids.add(id);
	}

	/** At the end of a round. */
	static void compare(List<Newcomers> areas) {
		Map<UUID, Newcomers> known = new HashMap<>();

		for (Newcomers area : areas) {
			for (UUID id : area.ids) {
				Newcomers other = known.putIfAbsent(id, area);
				if (other != null && other != area) Guard.report(Crossing.Kind.FAULT_B, () -> "two areas have added an entity with the UUID " + id + " at the same time", null);
			}

			area.ids.clear();
		}
	}
}
