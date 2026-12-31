/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.partsave;

import java.util.Set;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.serialization.Codec;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import weftfabric.runtime.partsave.PartSave;

import net.minecraft.nbt.ByteTag;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.level.storage.ValueOutput;

@Mixin(TagValueOutput.class)
abstract class TagValueOutputMixin implements PartSave.Choosy {
	@Shadow
	@Final
	private CompoundTag output;

	@Unique
	private @Nullable Set<String> weft$wanted;

	@Override
	public void weft$keepOnly(Set<String> names) {
		weft$wanted = names;
	}

	@Unique
	private boolean weft$isUnwanted(String name) {
		return weft$wanted != null && !weft$wanted.contains(name);
	}

	@WrapMethod(method = "store(Ljava/lang/String;Lcom/mojang/serialization/Codec;Ljava/lang/Object;)V")
	private <T> void weft$storeWanted(String name, Codec<T> codec, T value, Operation<Void> original) {
		if (weft$isUnwanted(name)) {
			output.put(name, ByteTag.ZERO);
		} else {
			original.call(name, codec, value);
		}
	}

	@Inject(method = "child", at = @At("RETURN"))
	private void weft$passOn(String name, CallbackInfoReturnable<ValueOutput> info) {
		if (weft$isUnwanted(name) && info.getReturnValue() instanceof PartSave.Choosy child) child.weft$keepOnly(Set.of());
	}

	@Inject(method = "childrenList", at = @At("RETURN"))
	private void weft$passOnToChildren(String name, CallbackInfoReturnable<ValueOutput.ValueOutputList> info) {
		if (weft$isUnwanted(name) && info.getReturnValue() instanceof PartSave.Choosy children) children.weft$keepOnly(Set.of());
	}

	@Inject(method = "list", at = @At("RETURN"))
	private <T> void weft$passOnToList(String name, Codec<T> codec, CallbackInfoReturnable<ValueOutput.TypedOutputList<T>> info) {
		if (weft$isUnwanted(name) && info.getReturnValue() instanceof PartSave.Choosy list) list.weft$keepOnly(Set.of());
	}
}
