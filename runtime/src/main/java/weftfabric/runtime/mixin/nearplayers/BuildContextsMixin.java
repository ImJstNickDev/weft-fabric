/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.nearplayers;

import java.util.Collection;
import java.util.List;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.brigadier.ResultConsumer;
import com.mojang.brigadier.context.CommandContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import weftfabric.runtime.nearplayers.NearPlayers;

import net.minecraft.commands.execution.tasks.BuildContexts;

@Mixin(BuildContexts.class)
abstract class BuildContextsMixin {
	/** The second list is what the previous stage left. */
	@WrapOperation(
			method = "execute",
			at = @At(value = "INVOKE", target = "Lcom/mojang/brigadier/context/ContextChain;runModifier(Lcom/mojang/brigadier/context/CommandContext;Ljava/lang/Object;Lcom/mojang/brigadier/ResultConsumer;Z)Ljava/util/Collection;", remap = false)
	)
	private Collection<?> weft$countSources(CommandContext<?> modifier, Object source, ResultConsumer<?> consumer, boolean forked, Operation<Collection<?>> original, @Local(ordinal = 1) List<?> sources) {
		int before = NearPlayers.stage(sources.size());

		try {
			return original.call(modifier, source, consumer, forked);
		} finally {
			NearPlayers.stage(before);
		}
	}
}
