/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.blockentities;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import weftfabric.runtime.blockentities.Vibrating;

import net.minecraft.world.level.gameevent.vibrations.VibrationSystem;

@Mixin(VibrationSystem.Listener.class)
abstract class VibrationListenerMixin {
	@Shadow
	@Final
	private VibrationSystem system;

	@Inject(method = "scheduleVibration", at = @At("RETURN"))
	private void weft$wake(CallbackInfo info) {
		if (system instanceof Vibrating block) block.weft$noteVibration();
	}
}
