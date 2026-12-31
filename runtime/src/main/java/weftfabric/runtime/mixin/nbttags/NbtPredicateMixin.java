/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.nbttags;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.advancements.critereon.NbtPredicate;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import weftfabric.runtime.nbttags.TagsPattern;

@Mixin(NbtPredicate.class)
abstract class NbtPredicateMixin {
	@Unique
	private @Nullable TagsPattern weft$tags;

	@Inject(method = "<init>", at = @At("RETURN"))
	private void weft$recognise(CompoundTag pattern, CallbackInfo info) {
		weft$tags = TagsPattern.of(pattern);
	}

	@WrapMethod(method = "matches(Lnet/minecraft/world/entity/Entity;)Z")
	private boolean weft$readTags(Entity entity, Operation<Boolean> original) {
		return weft$tags == null ? original.call(entity) : weft$tags.matches(entity, () -> original.call(entity));
	}
}
