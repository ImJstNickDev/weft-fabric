/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.areas;

import java.util.function.Supplier;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@Mixin(targets = "mod.chiselsandbits.utils.SimpleMaxSizedCache", remap = false)
abstract class ModChiselsMixin {
	/** It looks whether the shape is there and then gets it. In between another area may have thrown it out. */
	@ModifyReturnValue(method = "get(Ljava/lang/Object;Ljava/util/function/Supplier;)Ljava/lang/Object;", at = @At("RETURN"))
	private Object weft$neverNull(Object value, Object key, Supplier<?> supplier) {
		return value == null ? supplier.get() : value;
	}
}
