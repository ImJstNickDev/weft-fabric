/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.blockentities;

import java.util.Iterator;
import java.util.List;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import weftfabric.launch.Features;
import weftfabric.runtime.Verify;
import weftfabric.runtime.blockentities.BlockEntityMarks;

import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.TickingBlockEntity;

@Mixin(Level.class)
abstract class LevelMixin {
	@Unique
	private static final String WEFT_FEATURE = "block-entity-marks";

	@Shadow
	@Final
	protected List<TickingBlockEntity> blockEntityTickers;

	@Unique
	private @Nullable BlockEntityMarks weft$marks;

	@ModifyExpressionValue(method = "tickBlockEntities", at = @At(value = "INVOKE", target = "Ljava/util/List;iterator()Ljava/util/Iterator;", remap = false))
	private Iterator<TickingBlockEntity> weft$visitOnlyAwake(Iterator<TickingBlockEntity> all) {
		if (weft$marks == null) {
			Level level = (Level) (Object) this;
			Verify verify = Features.isVerified(WEFT_FEATURE) ? Verify.of(WEFT_FEATURE) : null;
			weft$marks = new BlockEntityMarks(blockEntityTickers, level::shouldTickBlocksAt, verify);
		}

		return weft$marks.walk();
	}
}
