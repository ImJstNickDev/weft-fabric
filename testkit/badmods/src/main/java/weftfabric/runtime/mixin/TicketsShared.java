/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import weftfabric.launch.SharedState;
import weftfabric.runtime.SharedAnswers;

/** Our code can name this class only as a text, and the build has to translate that too. */
@Mixin(targets = "net.minecraft.server.level.DistanceManager$PlayerTicketTracker")
abstract class TicketsShared {
	@Shadow
	@SharedState.Check(by = SharedAnswers.class, method = "beforeHiddenWrite", count = 2)
	private int viewDistance;
}
