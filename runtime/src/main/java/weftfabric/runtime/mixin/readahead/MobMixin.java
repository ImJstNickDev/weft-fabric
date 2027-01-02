/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.readahead;

import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import weftfabric.runtime.readahead.ReadAhead;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.control.LookControl;
import net.minecraft.world.entity.ai.control.MoveControl;
import net.minecraft.world.entity.ai.goal.GoalSelector;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.level.Level;

@Mixin(Mob.class)
abstract class MobMixin extends LivingEntity implements ReadAhead.OfMob {
	@Shadow
	protected int xpReward;
	@Shadow
	private @Nullable LivingEntity target;
	@Shadow
	protected LookControl lookControl;
	@Shadow
	protected MoveControl moveControl;
	@Shadow
	protected PathNavigation navigation;
	@Shadow
	@Final
	protected GoalSelector goalSelector;
	@Shadow
	@Final
	protected GoalSelector targetSelector;

	private MobMixin(EntityType<? extends LivingEntity> type, Level level) {
		super(type, level);
	}

	@Override
	public int weft$readMobFields() {
		return noActionTime + hurtTime + useItemRemaining + xpReward + (equipment == null ? 1 : 0) + (target == null ? 1 : 0);
	}

	/** Asking for the class reads the object without a method that a mod may have changed. */
	@Override
	public int weft$readMobParts() {
		return (((Object) lookControl).getClass() == ((Object) moveControl).getClass() ? 1 : 0)
				+ (((Object) navigation).getClass() == ((Object) brain).getClass() ? 1 : 0)
				+ (((Object) goalSelector).getClass() == ((Object) targetSelector).getClass() ? 1 : 0);
	}

	@Override
	public int weft$readMobValues() {
		return ((ReadAhead.OfList) goalSelector).weft$read() + ((ReadAhead.OfList) targetSelector).weft$read();
	}
}
