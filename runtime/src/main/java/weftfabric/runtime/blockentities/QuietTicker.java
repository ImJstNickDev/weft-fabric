/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.blockentities;

import org.jetbrains.annotations.Nullable;

import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.SculkCatalystBlockEntity;

/** The ticker that calls a block entity, in contrast to the ones that stand for sleep or for the end. */
public interface QuietTicker {
	@Nullable Quiet weft$quiet();

	static @Nullable Quiet of(BlockEntity block) {
		if (block instanceof SculkCatalystBlockEntity catalyst) return (Quiet) catalyst.getListener().getSculkSpreader();
		return block instanceof Quiet quiet ? quiet : null;
	}
}
