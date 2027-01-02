/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.areas;

import java.util.Optional;
import java.util.function.BiPredicate;
import java.util.function.Predicate;
import java.util.stream.Stream;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import weftfabric.runtime.areas.PointsOfInterest;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiRecord;
import net.minecraft.world.entity.ai.village.poi.PoiType;

@Mixin(PoiManager.class)
abstract class TablesPoiManagerMixin {
	@ModifyReturnValue(method = {"getInSquare", "getInRange", "getInChunk"}, at = @At("RETURN"))
	private Stream<PoiRecord> weft$collectPoints(Stream<PoiRecord> points) {
		return PointsOfInterest.collect(points);
	}

	@WrapMethod(method = "take")
	private Optional<BlockPos> weft$takePoint(Predicate<Holder<PoiType>> type, BiPredicate<Holder<PoiType>, BlockPos> condition, BlockPos around, int distance, Operation<Optional<BlockPos>> original) {
		if (!PointsOfInterest.areShared()) return original.call(type, condition, around, distance);

		return PointsOfInterest.take((PoiManager) (Object) this, type, condition, around, distance, point -> ((TablesPoiRecordInvoker) point).weft$acquireTicket());
	}
}
