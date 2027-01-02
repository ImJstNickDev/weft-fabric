/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.areas;

import java.util.Set;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

import net.minecraft.util.debug.DebugSubscription;
import net.minecraft.util.debug.DebugSubscriptions;
import net.minecraft.util.debug.LevelDebugSynchronizers;

/**
 * The chart of the tick times gets its numbers from the server and not from the levels. If an operator watches nothing else, a
 * level can go on sleeping: it would only write down for nobody what each turn does, and the areas would have to wait for that.
 */
@Mixin(LevelDebugSynchronizers.class)
abstract class LevelDebugMixin {
	@Shadow
	private Set<DebugSubscription<?>> enabledSubscriptions;

	@ModifyExpressionValue(method = "tick", at = @At(value = "INVOKE", target = "Ljava/util/Set;isEmpty()Z"))
	private boolean weft$sleepBehindChart(boolean isEmpty) {
		return isEmpty || enabledSubscriptions.size() == 1 && enabledSubscriptions.contains(DebugSubscriptions.DEDICATED_SERVER_TICK_TIME);
	}
}
