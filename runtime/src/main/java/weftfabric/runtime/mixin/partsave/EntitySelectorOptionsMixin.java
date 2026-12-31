/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.partsave;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import weftfabric.runtime.partsave.PartSave;

import net.minecraft.commands.arguments.selector.options.EntitySelectorOptions;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.storage.TagValueOutput;

/** The test of the option {@code nbt=}, a lambda. */
@Mixin(EntitySelectorOptions.class)
abstract class EntitySelectorOptionsMixin {
	@ModifyExpressionValue(method = "method_9957", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/storage/TagValueOutput;createWithContext(Lnet/minecraft/util/ProblemReporter;Lnet/minecraft/core/HolderLookup$Provider;)Lnet/minecraft/world/level/storage/TagValueOutput;"))
	private static TagValueOutput weft$prepare(TagValueOutput output, @Local(argsOnly = true) CompoundTag pattern) {
		PartSave.prepare(output, pattern.keySet());
		return output;
	}

	@ModifyExpressionValue(method = "method_9957", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/storage/TagValueOutput;buildResult()Lnet/minecraft/nbt/CompoundTag;"))
	private static CompoundTag weft$finish(CompoundTag saved, @Local(argsOnly = true) CompoundTag pattern, @Local(argsOnly = true) Entity entity) {
		return PartSave.finish(saved, entity, pattern.keySet());
	}
}
