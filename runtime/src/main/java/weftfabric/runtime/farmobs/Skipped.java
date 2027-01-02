/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.farmobs;

import java.util.function.Consumer;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;

/**
 * Never executed, see docs/architecture.md. What mods do inside of the turn of a mob is not listed: it comes 20 times less often, which is
 * what the feature is for.
 */
final class Skipped {
	private Skipped() { }

	static void methods(ServerLevel level, Consumer<Entity> turn, Entity entity) {
		level.guardEntityTick(turn, entity);
		level.tickNonPassenger(entity);
	}
}
