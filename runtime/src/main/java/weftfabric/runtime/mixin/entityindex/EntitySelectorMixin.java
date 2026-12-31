/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.entityindex;

import java.util.List;
import java.util.function.Predicate;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import weftfabric.runtime.earlyfilter.EarlyFilter;
import weftfabric.runtime.entityindex.EntityIndex;
import weftfabric.runtime.entityindex.Wanted;

import net.minecraft.Util;
import net.minecraft.commands.arguments.selector.EntitySelector;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.flag.FeatureFlagSet;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

@Mixin(EntitySelector.class)
abstract class EntitySelectorMixin {
	@Shadow
	@Final
	private EntityTypeTest<Entity, ?> type;

	@Shadow
	@Final
	private List<Predicate<Entity>> contextFreePredicates;

	@Unique
	private @Nullable Wanted weft$wanted;

	/** The conditions that the index does not answer. */
	@Unique
	private List<Predicate<Entity>> weft$others = List.of();

	/** Set while the test for the entities that the index gives is put together. */
	@Unique
	private boolean weft$afterIndex;

	@Inject(method = "<init>", at = @At("RETURN"))
	private void weft$findWanted(CallbackInfo info) {
		if (EntityIndex.ON) weft$wanted = Wanted.of(type, contextFreePredicates);
		if (weft$wanted != null) weft$others = weft$wanted.others(contextFreePredicates);
	}

	@ModifyArg(
			method = "addEntities",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerLevel;getEntities(Lnet/minecraft/world/level/entity/EntityTypeTest;Ljava/util/function/Predicate;Ljava/util/List;I)V")
	)
	private EntityTypeTest<Entity, ?> weft$askForTags(EntityTypeTest<Entity, ?> original) {
		Wanted wanted = EarlyFilter.wantedBy((EntitySelector) (Object) this, weft$wanted);
		return wanted == null ? original : wanted;
	}

	/** The first call is for the selector that means the entity itself. */
	@WrapOperation(
			method = "findEntities",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/commands/arguments/selector/EntitySelector;getPredicate(Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/AABB;Lnet/minecraft/world/flag/FeatureFlagSet;)Ljava/util/function/Predicate;", ordinal = 1)
	)
	private Predicate<Entity> weft$askOnlyOthers(EntitySelector self, Vec3 position, @Nullable AABB box, FeatureFlagSet features, Operation<Predicate<Entity>> original) {
		if (weft$wanted == null || box != null) return original.call(self, position, box, features);

		if (EntityIndex.VERIFY != null) {
			Predicate<Entity> all = original.call(self, position, null, features);
			Predicate<Entity> known = Util.allOf(contextFreePredicates.stream().filter(condition -> !weft$others.contains(condition)).toList());
			return entity -> {
				if (!known.test(entity)) EntityIndex.VERIFY.report(() -> "found without asking: " + entity);
				return all.test(entity);
			};
		}

		weft$afterIndex = true;

		try {
			return original.call(self, position, null, features);
		} finally {
			weft$afterIndex = false;
		}
	}

	@ModifyExpressionValue(method = "getPredicate", at = @At(value = "FIELD", target = "Lnet/minecraft/commands/arguments/selector/EntitySelector;contextFreePredicates:Ljava/util/List;"))
	private List<Predicate<Entity>> weft$leaveOutKnown(List<Predicate<Entity>> all) {
		return weft$afterIndex ? weft$others : all;
	}

	@WrapOperation(
			method = "addEntities",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerLevel;getEntities(Lnet/minecraft/world/level/entity/EntityTypeTest;Lnet/minecraft/world/phys/AABB;Ljava/util/function/Predicate;Ljava/util/List;I)V")
	)
	private void weft$searchOnlyIfPossible(ServerLevel level, EntityTypeTest<Entity, ?> test, AABB box, Predicate<Entity> condition, List<Entity> found, int limit, Operation<Void> original) {
		boolean none = EntityIndex.ON && ((EntityIndex.Searchable) level).weft$hasNoneIn(weft$wanted == null ? test : weft$wanted, box);
		if (none && EntityIndex.VERIFY == null) return;

		int before = found.size();
		original.call(level, test, box, condition, found, limit);
		if (none) EntityIndex.VERIFY.compare(false, found.size() != before, () -> "found " + found + " in " + box);
	}
}
