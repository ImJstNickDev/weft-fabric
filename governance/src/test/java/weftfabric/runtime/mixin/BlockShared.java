/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import weftfabric.launch.SharedState;
import weftfabric.runtime.Runs;
import weftfabric.testgame.Block;

@Mixin(Block.class)
abstract class BlockShared {
	@Shadow
	@SharedState.Context(by = Runs.class, read = "get", reads = 4, write = "set", writes = 1)
	int runs;
}
