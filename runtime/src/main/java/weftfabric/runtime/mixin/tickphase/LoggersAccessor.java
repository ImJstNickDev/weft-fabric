/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.tickphase;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.gen.Accessor;

@Pseudo
@Mixin(targets = "carpettisaddition.logging.TISAdditionLoggerRegistry", remap = false)
public interface LoggersAccessor {
	@Accessor("__movement")
	static boolean weft$movement() {
		throw new AssertionError();
	}

	@Accessor("__portalCreation")
	static boolean weft$portalCreation() {
		throw new AssertionError();
	}
}
