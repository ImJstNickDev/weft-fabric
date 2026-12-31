/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.standing;

import java.util.List;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Never executed, see docs/architecture.md. */
final class Skipped {
	private Skipped() { }

	static void methods(Level level, Entity entity, AABB box, Vec3 movement) {
		level.getEntityCollisions(entity, box);
		level.getBlockCollisions(entity, box);
		Entity.collideBoundingBox(entity, movement, box, level, List.of());
		entity.maxUpStep();
	}
}
