/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.nbttags;

import net.minecraft.advancements.critereon.NbtPredicate;
import net.minecraft.nbt.Tag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueOutput;

/** Never executed, see docs/architecture.md. Extends Entity because one of the methods is protected. */
abstract class Skipped extends Entity {
	private Skipped(EntityType<?> type, Level level) {
		super(type, level);
	}

	void methods(NbtPredicate predicate, Tag saved, ValueOutput output) {
		NbtPredicate.getEntityTagToCompare(this);
		predicate.matches(saved);
		saveWithoutId(output);
		addAdditionalSaveData(output);
	}
}
