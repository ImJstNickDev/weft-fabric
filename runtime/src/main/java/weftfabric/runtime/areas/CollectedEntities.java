/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.areas;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import net.minecraft.world.entity.Entity;

/** Takes the place of the turn when a loop only says who would have one. Whoever prepares turns inside of the loop has nothing to do. */
public final class CollectedEntities implements Consumer<Entity> {
	final List<Entity> all = new ArrayList<>();

	@Override
	public void accept(Entity entity) {
		all.add(entity);
	}
}
