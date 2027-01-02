/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.areas;

import java.util.function.Predicate;
import java.util.stream.Stream;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import org.spongepowered.asm.mixin.Dynamic;
import org.spongepowered.asm.mixin.Mixin;
import weftfabric.runtime.areas.PointsOfInterest;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiRecord;
import net.minecraft.world.entity.ai.village.poi.PoiType;

/** Lithium looks for the nearest point step by step, and asks for the condition of the caller in between. */
@Mixin(PoiManager.class)
abstract class TablesLithiumPoiMixin {
	@Dynamic("added by Lithium")
	@WrapMethod(method = "streamOutwards", remap = false)
	private Stream<PoiRecord> weft$collectOutwards(BlockPos pos, int distance, PoiManager.Occupancy occupancy, boolean isSquare, boolean isLowerFirst, Predicate<Holder<PoiType>> type, Predicate<PoiRecord> condition,
			Operation<Stream<PoiRecord>> original) {
		return PointsOfInterest.collect(asked -> original.call(pos, distance, occupancy, isSquare, isLowerFirst, type, asked), condition);
	}
}
