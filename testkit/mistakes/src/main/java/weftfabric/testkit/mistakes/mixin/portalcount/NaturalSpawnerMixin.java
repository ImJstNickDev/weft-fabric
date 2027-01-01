/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.mistakes.mixin.portalcount;

import com.google.common.collect.Iterables;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import weftfabric.testkit.mistakes.Arrivals;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.NaturalSpawner;

@Mixin(NaturalSpawner.class)
abstract class NaturalSpawnerMixin {
	@ModifyVariable(method = "createState", at = @At("HEAD"), argsOnly = true)
	private static Iterable<Entity> weft$leaveOut(Iterable<Entity> all) {
		return Iterables.filter(all, entity -> !(Arrivals.cameFrom(entity, EntitySpawnReason.STRUCTURE)));
	}
}
