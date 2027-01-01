/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.probe.mixin.trace;

import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import weftfabric.testkit.probe.LevelEvents;

import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

@Mixin(BlockEntity.class)
abstract class BlockEntityMixin {
	@Shadow
	@Nullable
	protected Level level;

	@Inject(method = "setChanged()V", at = @At("HEAD"))
	private void weft$recordChange(CallbackInfo info) {
		LevelEvents events = LevelEvents.of(level);

		if (events != null) {
			events.saved((BlockEntity) (Object) this);
		}
	}
}
