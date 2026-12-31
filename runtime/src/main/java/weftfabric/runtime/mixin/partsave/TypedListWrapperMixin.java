/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.partsave;

import java.util.Set;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import weftfabric.runtime.partsave.PartSave;

import net.minecraft.nbt.ByteTag;
import net.minecraft.nbt.ListTag;

@Mixin(targets = "net.minecraft.world.level.storage.TagValueOutput$TypedListWrapper")
abstract class TypedListWrapperMixin<T> implements PartSave.Choosy {
	@Shadow
	@Final
	private ListTag output;

	@Unique
	private boolean weft$unwanted;

	@Override
	public void weft$keepOnly(Set<String> names) {
		weft$unwanted = true;
	}

	@WrapMethod(method = "add")
	private void weft$addWanted(T value, Operation<Void> original) {
		if (weft$unwanted) {
			output.add(ByteTag.ZERO);
		} else {
			original.call(value);
		}
	}
}
