/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.areas;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import org.spongepowered.asm.mixin.Mixin;
import weftfabric.runtime.areas.Here;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;

@Mixin(ServerLevel.class)
abstract class ContextLootMixin {
	@WrapMethod(method = "getRandomSequence")
	private RandomSource weft$takeLootNumbers(ResourceLocation id, Operation<RandomSource> original) {
		return Here.lootNumbers((ServerLevel) (Object) this, () -> original.call(id));
	}
}
