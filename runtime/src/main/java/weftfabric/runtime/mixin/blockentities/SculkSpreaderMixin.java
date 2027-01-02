/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.blockentities;

import java.util.List;

import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import weftfabric.runtime.blockentities.Marked;
import weftfabric.runtime.blockentities.Quiet;

import net.minecraft.world.level.block.SculkSpreader;

/** What a catalyst has to do. The one that places sculk in new chunks has no entry. */
@Mixin(SculkSpreader.class)
abstract class SculkSpreaderMixin implements Quiet {
	@Shadow
	private List<SculkSpreader.ChargeCursor> cursors;

	@Unique
	private @Nullable Marked weft$entry;

	@Override
	public boolean weft$hasNothingToDo() {
		return cursors.isEmpty();
	}

	@Override
	public void weft$setEntry(Marked entry) {
		weft$entry = entry;
	}

	/** Every charge comes through here, also a loaded one. */
	@Inject(method = "addCursor", at = @At("RETURN"))
	private void weft$wake(CallbackInfo info) {
		if (weft$entry != null) weft$entry.weft$lookAgain();
	}
}
