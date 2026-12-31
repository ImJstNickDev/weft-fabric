/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.nearplayers;

import java.util.List;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Predicate;

import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import weftfabric.runtime.nearplayers.NearPlayers;

import net.minecraft.advancements.critereon.MinMaxBounds;
import net.minecraft.commands.arguments.selector.EntitySelector;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

@Mixin(EntitySelector.class)
abstract class EntitySelectorMixin implements NearPlayers.Selector {
	@Shadow
	@Final
	private List<Predicate<Entity>> contextFreePredicates;

	@Shadow
	@Final
	private @Nullable MinMaxBounds.Doubles range;

	@Shadow
	@Final
	private Function<Vec3, Vec3> position;

	@Shadow
	@Final
	private @Nullable AABB aabb;

	@Shadow
	@Final
	private @Nullable String playerName;

	@Shadow
	@Final
	private @Nullable UUID entityUUID;

	@Override
	public MinMaxBounds.@Nullable Doubles weft$range() {
		return playerName == null && entityUUID == null ? range : null;
	}

	@Override
	public boolean weft$isPlain() {
		return contextFreePredicates.isEmpty() && range == null && aabb == null && playerName == null && entityUUID == null;
	}

	@Override
	public boolean weft$isCentered() {
		return position.apply(Vec3.ZERO) == Vec3.ZERO;
	}
}
