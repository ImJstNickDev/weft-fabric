/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.mistakes;

import java.util.Map;
import java.util.WeakHashMap;

import net.minecraft.world.entity.Entity;

/** Who has just come from another area. */
public final class Crossing {
	private static final int JUST = 2;
	private static final Map<Entity, Long> ARRIVALS = new WeakHashMap<>();

	private Crossing() {
	}

	public static void add(Entity entity) {
		ARRIVALS.put(entity, entity.level().getGameTime());
	}

	public static boolean isNew(Entity entity) {
		Long arrival = ARRIVALS.get(entity);
		return arrival != null && entity.level().getGameTime() - arrival <= JUST;
	}
}
