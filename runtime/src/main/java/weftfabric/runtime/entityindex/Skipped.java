/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.entityindex;

import java.util.List;
import java.util.function.Predicate;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.AbortableIterationConsumer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.entity.EntityLookup;
import net.minecraft.world.level.entity.EntitySectionStorage;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.level.entity.LevelEntityGetter;
import net.minecraft.world.phys.AABB;

/** Never executed, see docs/architecture.md. */
final class Skipped {
	private Skipped() { }

	static void methods(ServerLevel level, LevelEntityGetter<Entity> entities, EntityLookup<Entity> lookup, EntitySectionStorage<Entity> sections, EntityTypeTest<Entity, Entity> test,
			AABB box, Predicate<Entity> condition, List<Entity> found, AbortableIterationConsumer<Entity> consumer, Entity entity) {
		// a search in an area where nothing can be found
		level.getEntities(test, box, condition, found, 1);
		entities.get(test, box, consumer);
		sections.getEntities(test, box, consumer);
		// a search through everything
		lookup.getEntities(test, consumer);
		test.tryCast(entity);
		entity.getTags();
	}
}
