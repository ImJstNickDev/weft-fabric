/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.census;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import org.spongepowered.asm.mixin.Mixin;
import weftfabric.runtime.census.Census;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.functions.CommandFunction;
import net.minecraft.server.ServerFunctionManager;

@Mixin(ServerFunctionManager.class)
abstract class ServerFunctionManagerMixin {
	@WrapMethod(method = "execute")
	private void weft$measure(CommandFunction<CommandSourceStack> function, CommandSourceStack source, Operation<Void> original) {
		if (Census.ON) {
			Census.runFunction(function.id(), () -> original.call(function, source));
		} else {
			original.call(function, source);
		}
	}
}
