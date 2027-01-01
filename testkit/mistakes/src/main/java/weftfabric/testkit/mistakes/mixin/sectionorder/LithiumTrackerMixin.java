/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.mistakes.mixin.sectionorder;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.IntStream;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.core.SectionPos;
import net.minecraft.world.level.entity.EntitySection;

/** Lithium keeps the sections around a hopper in a list of its own. */
@Pseudo
@Mixin(targets = "net.caffeinemc.mods.lithium.common.tracking.entity.SectionedEntityMovementTracker", remap = false)
abstract class LithiumTrackerMixin {
	@Shadow
	ArrayList<EntitySection<?>> sortedSections;
	@Shadow
	boolean[] sectionVisible;
	@Unique
	private final List<Long> weft$places = new ArrayList<>();

	@WrapOperation(method = "register", at = @At(value = "INVOKE", target = "Lnet/minecraft/core/SectionPos;asLong(III)J", remap = true), remap = false)
	private long weft$remember(int x, int y, int z, Operation<Long> original) {
		long place = original.call(x, y, z);
		weft$places.add(place);
		return place;
	}

	@Inject(method = "register", at = @At("RETURN"), remap = false)
	private void weft$firstAlongX(CallbackInfo info) {
		int[] order = IntStream.range(0, weft$places.size()).boxed()
				.sorted(Comparator.comparingInt((Integer index) -> SectionPos.z(weft$places.get(index))).thenComparingInt(index -> SectionPos.x(weft$places.get(index)))
						.thenComparingInt(index -> SectionPos.y(weft$places.get(index)))).mapToInt(Integer::intValue).toArray();
		List<EntitySection<?>> sections = List.copyOf(sortedSections);
		boolean[] visible = sectionVisible.clone();

		for (int index = 0; index < order.length; index++) {
			sortedSections.set(index, sections.get(order[index]));
			sectionVisible[index] = visible[order[index]];
		}

		weft$places.clear();
	}
}
