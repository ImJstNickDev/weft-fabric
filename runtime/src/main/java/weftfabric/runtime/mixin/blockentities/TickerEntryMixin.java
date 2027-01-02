/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.blockentities;

import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import weftfabric.runtime.blockentities.BlockEntityMarks;
import weftfabric.runtime.blockentities.Marked;

import net.minecraft.world.level.block.entity.TickingBlockEntity;

/** Lithium puts a block entity to sleep and wakes it with the same method with which the chunk exchanges the ticker. */
@Mixin(targets = "net.minecraft.world.level.chunk.LevelChunk$RebindableTickingBlockEntityWrapper")
abstract class TickerEntryMixin implements Marked {
	@Shadow
	private TickingBlockEntity ticker;

	@Unique
	private @Nullable BlockEntityMarks weft$marks;

	@Unique
	private long weft$number;

	@Inject(method = "rebind", at = @At("RETURN"))
	private void weft$noteTicker(CallbackInfo info) {
		weft$lookAgain();
	}

	@Override
	public TickingBlockEntity weft$ticker() {
		return ticker;
	}

	@Override
	public long weft$number() {
		return weft$number;
	}

	@Override
	public void weft$setPlace(BlockEntityMarks marks, long number) {
		weft$marks = marks;
		weft$number = number;
	}

	@Override
	public void weft$lookAgain() {
		if (weft$marks != null) weft$marks.lookAgain(this);
	}
}
