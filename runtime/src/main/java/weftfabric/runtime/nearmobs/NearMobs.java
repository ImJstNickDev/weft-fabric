/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.nearmobs;

import org.jetbrains.annotations.Nullable;
import weftfabric.launch.Features;
import weftfabric.runtime.Verify;
import weftfabric.runtime.mixin.nearmobs.SectionManagerAccessor;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.entity.PersistentEntitySectionManager;
import net.minecraft.world.phys.AABB;

public final class NearMobs {
	private static final String FEATURE = "near-mobs";
	public static final @Nullable Verify VERIFY = Features.isVerified(FEATURE) ? Verify.of(FEATURE) : null;

	private NearMobs() { }

	/** Only for living things: items keep their own search, and some of all living things are nearly always near. */
	public static boolean nobodyIn(PersistentEntitySectionManager<?> entities, Class<?> type, AABB box) {
		return type != LivingEntity.class && LivingEntity.class.isAssignableFrom(type)
				&& ((ClassCounts.Searchable) ((SectionManagerAccessor) entities).weft$sections()).weft$hasNobodyIn(type, box);
	}
}
