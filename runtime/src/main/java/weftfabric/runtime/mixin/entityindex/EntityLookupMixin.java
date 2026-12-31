/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.entityindex;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import weftfabric.runtime.entityindex.EntityIndex;

import net.minecraft.util.AbortableIterationConsumer;
import net.minecraft.world.level.entity.EntityAccess;
import net.minecraft.world.level.entity.EntityLookup;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.phys.AABB;

@Mixin(EntityLookup.class)
abstract class EntityLookupMixin<T extends EntityAccess> implements EntityIndex.Searchable {
	@Shadow
	@Final
	private Int2ObjectMap<T> byId;

	@Unique
	private final EntityIndex weft$index = new EntityIndex();

	@WrapOperation(method = "add", at = @At(value = "INVOKE", target = "Lit/unimi/dsi/fastutil/ints/Int2ObjectMap;put(ILjava/lang/Object;)Ljava/lang/Object;", remap = false))
	private Object weft$noteAdded(Int2ObjectMap<T> all, int id, Object entity, Operation<Object> original) {
		Object replaced = original.call(all, id, entity);
		weft$index.added((EntityAccess) entity, replaced);
		return replaced;
	}

	@WrapOperation(method = "remove", at = @At(value = "INVOKE", target = "Lit/unimi/dsi/fastutil/ints/Int2ObjectMap;remove(I)Ljava/lang/Object;", remap = false))
	private Object weft$noteRemoved(Int2ObjectMap<T> all, int id, Operation<Object> original) {
		Object removed = original.call(all, id);
		weft$index.removed(removed);
		return removed;
	}

	@WrapMethod(method = "getEntities")
	private <U extends T> void weft$visitOnlyFitting(EntityTypeTest<T, U> test, AbortableIterationConsumer<U> visitor, Operation<Void> original) {
		weft$index.visit(test, visitor, byId.values(), () -> original.call(test, visitor));
	}

	@Override
	public boolean weft$hasNoneIn(EntityTypeTest<?, ?> wanted, AABB box) {
		return weft$index.hasNoneIn(wanted, box, byId.values());
	}
}
