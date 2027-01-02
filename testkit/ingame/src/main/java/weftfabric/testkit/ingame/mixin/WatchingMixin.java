/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.ingame.mixin;

import java.util.List;

import it.unimi.dsi.fastutil.objects.ObjectCollection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import weftfabric.runtime.watched.Watching;
import weftfabric.testkit.ingame.visible.Scene;

import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerPlayer;

/** Takes the shortcut away from some levels. */
@Mixin(value = Watching.class, remap = false)
abstract class WatchingMixin {
	@Inject(method = "step", at = @At("HEAD"), cancellable = true)
	private static void askAll(ChunkMap level, ServerPlayer player, ObjectCollection<?> all, CallbackInfoReturnable<ObjectCollection<?>> info) {
		if (Scene.isOriginal(level)) {
			info.setReturnValue(all);
		} else {
			Scene.countShortcut();
		}
	}

	@Inject(method = "lookAfterSections", at = @At("HEAD"), cancellable = true)
	private static void askAll(ChunkMap level, List<ServerPlayer> players, ObjectCollection<?> all, CallbackInfoReturnable<ObjectCollection<?>> info) {
		if (Scene.isOriginal(level)) info.setReturnValue(all);
	}
}
