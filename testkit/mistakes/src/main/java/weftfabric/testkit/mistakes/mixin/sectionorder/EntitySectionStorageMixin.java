/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.mistakes.mixin.sectionorder;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

import net.minecraft.core.SectionPos;
import net.minecraft.util.AbortableIterationConsumer;
import net.minecraft.world.level.entity.EntityAccess;
import net.minecraft.world.level.entity.EntitySection;
import net.minecraft.world.level.entity.EntitySectionStorage;
import net.minecraft.world.phys.AABB;

@Mixin(EntitySectionStorage.class)
abstract class EntitySectionStorageMixin<T extends EntityAccess> {
	@Shadow
	@Final
	private Long2ObjectMap<EntitySection<T>> sections;

	@WrapMethod(method = "forEachAccessibleNonEmptySection")
	private void weft$firstAlongX(AABB box, AbortableIterationConsumer<EntitySection<T>> visitor, Operation<Void> original) {
		for (int z = SectionPos.posToSectionCoord(box.minZ - 2.0); z <= SectionPos.posToSectionCoord(box.maxZ + 2.0); z++) {
			for (int x = SectionPos.posToSectionCoord(box.minX - 2.0); x <= SectionPos.posToSectionCoord(box.maxX + 2.0); x++) {
				for (int y = SectionPos.posToSectionCoord(box.minY - 4.0); y <= SectionPos.posToSectionCoord(box.maxY); y++) {
					EntitySection<T> section = sections.get(SectionPos.asLong(x, y, z));

					if (section != null && !section.isEmpty() && section.getStatus().isAccessible() && visitor.accept(section).shouldAbort()) {
						return;
					}
				}
			}
		}
	}
}
