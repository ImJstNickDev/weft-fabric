/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.entityindex;

import java.util.HashSet;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import weftfabric.runtime.entityindex.EntityIndex;
import weftfabric.runtime.entityindex.ObservedTags;

import net.minecraft.world.entity.Entity;

@Mixin(Entity.class)
abstract class EntityMixin {
	/** The only call of newHashSet in the constructor creates the scoreboard tags. */
	@ModifyExpressionValue(method = "<init>", at = @At(value = "INVOKE", target = "Lcom/google/common/collect/Sets;newHashSet()Ljava/util/HashSet;", remap = false))
	private HashSet<String> weft$observeTags(HashSet<String> original) {
		return EntityIndex.ON ? new ObservedTags((Entity) (Object) this) : original;
	}
}
