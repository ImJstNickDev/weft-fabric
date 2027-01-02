/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.crowds;

import net.minecraft.world.entity.Entity;

/** Never executed, see docs/architecture.md. */
final class Skipped {
	private Skipped() { }

	static void methods(Entity entity) {
		entity.getBoundingBox().intersects(entity.getBoundingBox());
	}
}
