/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.earlyfilter;

import java.util.List;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.function.Predicate;

import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import weftfabric.runtime.earlyfilter.SelectorParts;

import net.minecraft.advancements.critereon.MinMaxBounds;
import net.minecraft.commands.arguments.selector.EntitySelector;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.phys.Vec3;

@Mixin(EntitySelector.class)
abstract class EntitySelectorMixin implements SelectorParts {
	@Shadow
	@Final
	private int maxResults;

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
	private BiConsumer<Vec3, List<? extends Entity>> order;

	@Shadow
	@Final
	private @Nullable String playerName;

	@Shadow
	@Final
	private @Nullable UUID entityUUID;

	@Shadow
	@Final
	private EntityTypeTest<Entity, ?> type;

	@Override
	public EntityTypeTest<Entity, ?> weft$type() {
		return type;
	}

	@Override
	public List<Predicate<Entity>> weft$conditions() {
		return contextFreePredicates;
	}

	@Override
	public MinMaxBounds.@Nullable Doubles weft$range() {
		return range;
	}

	@Override
	public boolean weft$hasNoName() {
		return playerName == null && entityUUID == null;
	}

	@Override
	public boolean weft$isCentered() {
		return position.apply(Vec3.ZERO) == Vec3.ZERO;
	}

	@Override
	public boolean weft$givesAll() {
		return maxResults == Integer.MAX_VALUE && order == EntitySelector.ORDER_ARBITRARY;
	}
}
