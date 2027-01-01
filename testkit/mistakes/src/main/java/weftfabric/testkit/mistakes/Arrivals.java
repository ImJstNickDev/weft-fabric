/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.mistakes;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;

/** Remembers how each mob came into the world. */
public final class Arrivals {
	private static final Map<UUID, EntitySpawnReason> REASONS = new ConcurrentHashMap<>();

	private Arrivals() {
	}

	public static void note(Entity entity, EntitySpawnReason reason) {
		REASONS.put(entity.getUUID(), reason);
	}

	public static boolean cameFrom(Entity entity, EntitySpawnReason reason) {
		return REASONS.get(entity.getUUID()) == reason;
	}
}
