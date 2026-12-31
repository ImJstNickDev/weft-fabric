/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.structures;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import weftfabric.runtime.structures.StructureStarts;

import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;

@Mixin(ChunkAccess.class)
abstract class ChunkAccessMixin {
	/** The game only does this while it makes a chunk, but the scripts of Carpet can do it at any time. */
	@Inject(method = "setStartForStructure", at = @At("RETURN"))
	private void weft$forgetStarts(CallbackInfo info) {
		if ((Object) this instanceof LevelChunk chunk && chunk.getLevel() instanceof StructureStarts.Keeping level) {
			level.weft$structureStarts().forget(chunk.getPos().toLong());
		}
	}
}
