/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.areas;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import org.spongepowered.asm.mixin.Mixin;
import weftfabric.runtime.areas.Crossing;
import weftfabric.runtime.areas.Exits;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.functions.CommandFunction;
import net.minecraft.server.ServerFunctionManager;

/** Applied last: whoever measures a function does it on the server thread, inside of the exit. */
@Mixin(value = ServerFunctionManager.class, priority = 2000)
abstract class ServerFunctionManagerMixin {
	@WrapMethod(method = "execute")
	private void weft$countFunction(CommandFunction<CommandSourceStack> function, CommandSourceStack source, Operation<Void> original) {
		Exits.leave(Crossing.FUNCTION, () -> original.call(function, source));
	}
}
