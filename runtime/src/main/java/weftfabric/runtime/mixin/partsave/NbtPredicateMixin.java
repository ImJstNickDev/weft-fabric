/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.partsave;

import java.util.Set;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import weftfabric.runtime.partsave.PartSave;

import net.minecraft.advancements.critereon.NbtPredicate;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.storage.TagValueOutput;

@Mixin(NbtPredicate.class)
abstract class NbtPredicateMixin {
	@Shadow
	@Final
	private CompoundTag tag;

	@WrapOperation(method = "matches(Lnet/minecraft/world/entity/Entity;)Z", at = @At(value = "INVOKE", target = "Lnet/minecraft/advancements/critereon/NbtPredicate;getEntityTagToCompare(Lnet/minecraft/world/entity/Entity;)Lnet/minecraft/nbt/CompoundTag;"))
	private CompoundTag weft$savePart(Entity entity, Operation<CompoundTag> original) {
		return PartSave.asking(tag.keySet(), () -> original.call(entity));
	}

	@ModifyExpressionValue(method = "getEntityTagToCompare", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/storage/TagValueOutput;createWithContext(Lnet/minecraft/util/ProblemReporter;Lnet/minecraft/core/HolderLookup$Provider;)Lnet/minecraft/world/level/storage/TagValueOutput;"))
	private static TagValueOutput weft$prepare(TagValueOutput output, @Share("wanted") LocalRef<Set<String>> wanted) {
		wanted.set(PartSave.takeWanted());
		PartSave.prepare(output, wanted.get());
		return output;
	}

	@ModifyExpressionValue(method = "getEntityTagToCompare", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/storage/TagValueOutput;buildResult()Lnet/minecraft/nbt/CompoundTag;"))
	private static CompoundTag weft$finish(CompoundTag saved, @Local(argsOnly = true) Entity entity, @Share("wanted") LocalRef<Set<String>> wanted) {
		return PartSave.finish(saved, entity, wanted.get());
	}
}
