/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.axiom;

import java.util.Map;
import java.util.Set;
import java.util.UUID;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import org.spongepowered.asm.mixin.Dynamic;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import weftfabric.runtime.axiom.MarkerWatch;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;

/** Later than Axiom's own mixin, which adds the method and the field used here. */
@Mixin(value = ServerLevel.class, priority = 1500)
abstract class ServerLevelMixin {
	@Dynamic("added by Axiom")
	@Shadow(remap = false)
	@Final
	private Map<UUID, ?> previousMarkerData;

	@Unique
	private final MarkerWatch weft$markerWatch = new MarkerWatch();

	@Dynamic("added by Axiom")
	@WrapMethod(method = "updateMarkerEntities", remap = false)
	private void weft$update(Operation<Void> original) {
		weft$markerWatch.update(previousMarkerData, original::call);
	}

	@Dynamic("added by Axiom")
	@ModifyExpressionValue(method = "updateMarkerEntities", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/entity/LevelEntityGetter;getAll()Ljava/lang/Iterable;", remap = true), remap = false)
	private Iterable<Entity> weft$onlyChanged(Iterable<Entity> all) {
		return weft$markerWatch.changed(all);
	}

	@Dynamic("added by Axiom")
	@ModifyExpressionValue(method = "updateMarkerEntities", at = @At(value = "INVOKE", target = "Ljava/util/Map;keySet()Ljava/util/Set;", ordinal = 0), remap = false)
	private Set<UUID> weft$onlyGone(Set<UUID> known) {
		return weft$markerWatch.gone(known);
	}
}
