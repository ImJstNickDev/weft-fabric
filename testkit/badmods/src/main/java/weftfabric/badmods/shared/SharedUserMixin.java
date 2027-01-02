/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.badmods.shared;

import java.util.function.BooleanSupplier;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import weftfabric.badmods.Ledger;
import weftfabric.badmods.Trace;

import net.minecraft.server.MinecraftServer;

/** Uses everything that the feature "shared" changes. MixinExtras adds this code after all other mixins. */
@Mixin(MinecraftServer.class)
abstract class SharedUserMixin {
	@Shadow
	private int tickCount;
	@Shadow
	private int ticksUntilAutosave;

	@Shadow
	public abstract int getTickCount();

	@WrapMethod(method = "getTickCount")
	private int readTicks(Operation<Integer> original) {
		Trace.run("shared: ticks of " + (tickCount >= 1_000_000 ? "ours" : "the game") + ", lock " + Thread.holdsLock(this) + ", autosave " + (ticksUntilAutosave > 0));
		return original.call();
	}

	/** The write itself moves into a method that MixinExtras makes. */
	@WrapOperation(method = "tickServer", at = @At(value = "FIELD", target = "Lnet/minecraft/server/MinecraftServer;tickCount:I", opcode = Opcodes.PUTFIELD))
	private void countTick(MinecraftServer server, int value, Operation<Void> original, @Local(argsOnly = true) BooleanSupplier time) {
		original.call(server, value);
		Trace.run("shared: counted " + (tickCount == getTickCount() && getTickCount() == value) + ", " + Ledger.kindOfMap());
		new Thread(() -> Trace.run("shared: visitor " + server.isSameThread()), "visitor").start();
	}
}
