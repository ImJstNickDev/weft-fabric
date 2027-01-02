/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testmod;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import weftfabric.testgame.Block;
import weftfabric.testgame.Lamp;
import weftfabric.testgame.Log;

/** Belongs to another mod. */
@Mixin(Block.class)
abstract class ForeignMixin {
	@Shadow
	static boolean isQuiet;
	@Shadow
	private int runs;

	@Inject(method = "hidden", at = @At("HEAD"))
	private void foreign(CallbackInfo info) {
		Log.LINES.add("foreign " + runs);
	}

	/** MixinExtras makes this after all other changes. */
	@WrapMethod(method = "hidden")
	private void around(Operation<Void> original) {
		Log.LINES.add("around " + runs);
		original.call();
	}

	@Inject(method = "run", at = @At("HEAD"))
	private void leftOut(CallbackInfo info) {
		Log.LINES.add("left out");
	}

	/** Nobody can load this class: Mixin makes another one from it when the game gets there. */
	static final class Switch {
		static void press() {
			Lamp.isLit = !Lamp.isLit;
			isQuiet = !isQuiet;
		}
	}
}
