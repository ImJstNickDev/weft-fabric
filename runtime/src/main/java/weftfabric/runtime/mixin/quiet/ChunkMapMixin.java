/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.quiet;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.objects.ObjectCollection;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import weftfabric.runtime.quiet.QuietTracker;

import net.minecraft.server.level.ChunkMap;

@Mixin(ChunkMap.class)
abstract class ChunkMapMixin {
	@Shadow
	@Final
	private Int2ObjectMap<?> entityMap;

	@ModifyExpressionValue(method = "tick()V", at = @At(value = "INVOKE", target = "Lit/unimi/dsi/fastutil/ints/Int2ObjectMap;values()Lit/unimi/dsi/fastutil/objects/ObjectCollection;", ordinal = 0, remap = false))
	private ObjectCollection<?> weft$leaveOutQuiet(ObjectCollection<?> all) {
		return QuietTracker.choose((ChunkMap) (Object) this, all);
	}

	@Inject(method = "tick()V", at = @At("RETURN"))
	private void weft$finish(CallbackInfo info) {
		QuietTracker.finish((ObjectCollection<?>) entityMap.values());
	}
}
