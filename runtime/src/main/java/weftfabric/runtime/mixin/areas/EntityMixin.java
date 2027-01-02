/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.areas;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import weftfabric.runtime.areas.AskedEntity;
import weftfabric.runtime.areas.Cell;
import weftfabric.runtime.areas.Crossing;
import weftfabric.runtime.areas.EntityKind;
import weftfabric.runtime.areas.Exits;
import weftfabric.runtime.areas.Journey;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.portal.TeleportTransition;

@Mixin(Entity.class)
abstract class EntityMixin implements AskedEntity {
	@Unique
	private @Nullable Cell weft$cell;
	@Unique
	private @Nullable EntityKind weft$kind;
	@Unique
	private @Nullable Journey weft$journey;

	@Override
	public @Nullable Cell weft$cell() {
		return weft$cell;
	}

	@Override
	public void weft$setCell(@Nullable Cell cell) {
		weft$cell = cell;
	}

	@Override
	public EntityKind weft$kind() {
		if (weft$kind == null) weft$kind = EntityKind.of((Entity) (Object) this);
		return weft$kind;
	}

	@Override
	public Journey weft$journey() {
		if (weft$journey == null) weft$journey = new Journey();
		return weft$journey;
	}

	@WrapMethod(method = "teleport")
	private Entity weft$countTeleport(TeleportTransition transition, Operation<Entity> original) {
		return Exits.leave(Crossing.TELEPORT, (Entity) (Object) this, () -> original.call(transition));
	}
}
