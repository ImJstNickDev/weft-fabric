/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.ingame.mixin;

import it.unimi.dsi.fastutil.objects.ObjectCollection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import weftfabric.runtime.quiet.QuietTracker;
import weftfabric.testkit.ingame.visible.Scene;

import net.minecraft.server.level.ChunkMap;

/** Lets the game look at every entity in some levels. */
@Mixin(value = QuietTracker.class, remap = false)
abstract class QuietTrackerMixin {
	@Inject(method = "choose", at = @At("HEAD"), cancellable = true)
	private static void askAll(ChunkMap level, ObjectCollection<?> all, CallbackInfoReturnable<ObjectCollection<?>> info) {
		if (Scene.isOriginal(level)) info.setReturnValue(all);
	}

	@Inject(method = "choose", at = @At("RETURN"))
	private static void count(ChunkMap level, ObjectCollection<?> all, CallbackInfoReturnable<ObjectCollection<?>> info) {
		Scene.countLeftOut(all.size() - info.getReturnValue().size());
	}
}
