/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.areas;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import org.spongepowered.asm.mixin.Mixin;
import weftfabric.runtime.areas.Notes;

import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ThreadedLevelLightEngine;

/** Light is worked out by another thread, in vanilla too, so no turn sees what becomes of it. */
@Mixin(ThreadedLevelLightEngine.class)
abstract class TablesLightMixin {
	@WrapMethod(method = "checkBlock")
	private void weft$noteBlock(BlockPos pos, Operation<Void> original) {
		BlockPos place = pos.immutable();
		Notes.make(() -> original.call(place));
	}

	@WrapMethod(method = "updateSectionStatus")
	private void weft$noteSection(SectionPos section, boolean isEmpty, Operation<Void> original) {
		Notes.make(() -> original.call(section, isEmpty));
	}
}
