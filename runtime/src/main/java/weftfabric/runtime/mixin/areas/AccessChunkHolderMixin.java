/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.areas;

import org.spongepowered.asm.mixin.Dynamic;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import weftfabric.runtime.areas.Access;

import net.minecraft.server.level.ChunkHolder;

/** Later than Lithium's own mixin. */
@Mixin(value = ChunkHolder.class, priority = 1500)
abstract class AccessChunkHolderMixin implements Access.Holder {
	@Dynamic("added by Lithium")
	@Shadow(remap = false)
	public abstract boolean lithium$updateLastAccessTime(long tick);

	@Override
	public boolean weft$isAskedFirst(long tick) {
		return lithium$updateLastAccessTime(tick);
	}
}
