/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.tickphase;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.gen.Accessor;

@Pseudo
@Mixin(targets = "carpettisaddition.CarpetTISAdditionSettings", remap = false)
public interface RulesAccessor {
	@Accessor("microTiming")
	static boolean weft$microTiming() {
		throw new AssertionError();
	}

	@Accessor("yeetUpdateSuppressionCrash")
	static boolean weft$yeetUpdateSuppressionCrash() {
		throw new AssertionError();
	}
}
