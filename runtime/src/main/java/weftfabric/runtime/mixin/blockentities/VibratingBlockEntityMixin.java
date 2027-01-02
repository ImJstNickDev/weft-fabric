/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.blockentities;

import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import weftfabric.runtime.blockentities.Marked;
import weftfabric.runtime.blockentities.Quiet;
import weftfabric.runtime.blockentities.Vibrating;

import net.minecraft.world.level.block.entity.SculkSensorBlockEntity;
import net.minecraft.world.level.block.entity.SculkShriekerBlockEntity;
import net.minecraft.world.level.gameevent.vibrations.VibrationSystem;

@Mixin({SculkSensorBlockEntity.class, SculkShriekerBlockEntity.class})
abstract class VibratingBlockEntityMixin implements Quiet, Vibrating {
	@Unique
	private @Nullable Marked weft$entry;

	@Override
	public boolean weft$hasNothingToDo() {
		VibrationSystem.Data data = ((VibrationSystem) this).getVibrationData();
		return data.getCurrentVibration() == null && data.getSelectionStrategy().chosenCandidate(Long.MAX_VALUE).isEmpty();
	}

	@Override
	public void weft$setEntry(Marked entry) {
		weft$entry = entry;
	}

	@Override
	public void weft$noteVibration() {
		if (weft$entry != null) weft$entry.weft$lookAgain();
	}

	/** The data of a command can bring a vibration too. */
	@Inject(method = "loadAdditional", at = @At("RETURN"))
	private void weft$noteLoaded(CallbackInfo info) {
		weft$noteVibration();
	}
}
