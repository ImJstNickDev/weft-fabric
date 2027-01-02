/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.crowds;

import java.util.Iterator;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import weftfabric.runtime.crowds.Crowds;

import net.minecraft.util.ClassInstanceMultiMap;
import net.minecraft.world.level.entity.EntityAccess;
import net.minecraft.world.level.entity.EntitySection;
import net.minecraft.world.phys.AABB;

/** After Lithium, whose search for those who can be pushed this changes. */
@Mixin(value = EntitySection.class, priority = 1500)
abstract class EntitySectionMixin<T extends EntityAccess> {
	@Shadow
	@Final
	private ClassInstanceMultiMap<T> storage;
	@Unique
	private Crowds<T> weft$crowds;

	@Inject(method = "add", at = @At("RETURN"))
	private void weft$addToCrowd(T entity, CallbackInfo info) {
		if (weft$crowds != null) weft$crowds.added(entity);
	}

	@Inject(method = "remove", at = @At("RETURN"))
	private void weft$removeFromCrowd(T entity, CallbackInfoReturnable<Boolean> info) {
		if (weft$crowds != null) weft$crowds.removed(entity);
	}

	/** Lithium goes through everybody in this section. Once it has made its own list of those who can be pushed, that one is used. */
	@ModifyExpressionValue(method = "lithium$collectPushableEntities", at = @At(value = "INVOKE", target = "Lnet/minecraft/util/ClassInstanceMultiMap;iterator()Ljava/util/Iterator;", remap = true),
			remap = false)
	private Iterator<T> weft$onlyNear(Iterator<T> all, @Local(argsOnly = true) AABB box) {
		if (weft$crowds == null) weft$crowds = new Crowds<>(storage);
		return weft$crowds.near(box, all);
	}
}
