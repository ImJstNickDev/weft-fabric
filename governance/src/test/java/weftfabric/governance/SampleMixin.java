/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.governance;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Overwrite;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.Slice;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

/** A mixin as mods have it, with one of everything. */
@Mixin(targets = {"game.Block", "game.Block$Part"}, priority = 1200)
abstract class SampleMixin implements Runnable {
	@Shadow
	@Mutable
	private int age;
	@Unique
	private long ticks;

	@Shadow
	abstract void shadowed();

	@Accessor("name")
	abstract String getName();

	@Inject(method = {"tick", "update()V"}, at = @At(value = "INVOKE", target = "Lgame/Block;grow()V", ordinal = 1), slice = @Slice(from = @At("HEAD")), cancellable = true, require = 1)
	private void onTick(int time, CallbackInfo info) {
		Runnable later = () -> ticks += time;
		later.run();
		count(time);
	}

	@ModifyConstant(method = "tick", constant = @Constant(intValue = 5))
	private static int slower(int old) {
		return old * 2;
	}

	/**
	 * Replaces the original.
	 *
	 * @author nobody
	 * @reason a test
	 */
	@Overwrite
	void grow() {
		shadowed();
	}

	@Unique
	private void count(int time) {
		age += time;
	}

	@Override
	public void run() {
		count(1);
	}

	@Environment(EnvType.CLIENT)
	private void onlyForClients() { }
}
