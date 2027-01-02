/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.mistakes.mixin.latesave;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;

/** As if a chunk were only marked as saved when another thread has written it, so everything that changed meanwhile is forgotten. */
@Mixin(ChunkAccess.class)
abstract class ChunkAccessMixin {
	@Unique
	private static final int WRITING = 20;
	@Unique
	private long weft$saved = -WRITING;

	@ModifyReturnValue(method = "tryMarkSaved", at = @At("RETURN"))
	private boolean weft$remember(boolean saved) {
		if (saved && (Object) this instanceof LevelChunk chunk) weft$saved = chunk.getLevel().getGameTime();
		return saved;
	}

	@WrapMethod(method = "markUnsaved")
	private void weft$forget(Operation<Void> original) {
		if (!((Object) this instanceof LevelChunk chunk) || chunk.getLevel() == null || chunk.getLevel().getGameTime() - weft$saved >= WRITING) original.call();
	}
}
