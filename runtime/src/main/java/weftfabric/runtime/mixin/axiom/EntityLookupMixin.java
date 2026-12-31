/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.axiom;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import weftfabric.runtime.axiom.MarkerWatch;

import net.minecraft.world.level.entity.EntityLookup;

@Mixin(EntityLookup.class)
abstract class EntityLookupMixin {
	@WrapOperation(method = "add", at = @At(value = "INVOKE", target = "Lit/unimi/dsi/fastutil/ints/Int2ObjectMap;put(ILjava/lang/Object;)Ljava/lang/Object;", remap = false))
	private Object weft$noteMarkerAdded(Int2ObjectMap<?> all, int id, Object entity, Operation<Object> original) {
		Object replaced = original.call(all, id, entity);
		MarkerWatch.note(replaced, false);
		MarkerWatch.note(entity, true);
		return replaced;
	}

	@WrapOperation(method = "remove", at = @At(value = "INVOKE", target = "Lit/unimi/dsi/fastutil/ints/Int2ObjectMap;remove(I)Ljava/lang/Object;", remap = false))
	private Object weft$noteMarkerRemoved(Int2ObjectMap<?> all, int id, Operation<Object> original) {
		Object removed = original.call(all, id);
		MarkerWatch.note(removed, false);
		return removed;
	}
}
