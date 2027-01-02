/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.areas;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import weftfabric.runtime.areas.Notes;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

/** The name is that of the running game, because the compiler does not know the mod. */
@Pseudo
@Mixin(targets = "com.supermartijn642.chunkloaders.ChunkLoaderBlockEntity", remap = false)
abstract class ModChunkLoaderMixin {
	/** {@code preRemoveSideEffects}: an explosion breaks a chunk loader. Its tickets and tables belong to the whole level. */
	@WrapMethod(method = "method_66473")
	private void weft$removeAtRest(BlockPos pos, BlockState state, Operation<Void> original) {
		Notes.make(() -> original.call(pos, state));
	}
}
