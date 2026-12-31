/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.entityindex;

import java.util.List;
import java.util.function.Predicate;

import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import weftfabric.runtime.entityindex.EntityIndex;
import weftfabric.runtime.entityindex.Wanted;

import net.minecraft.commands.arguments.selector.EntitySelector;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.entity.EntityTypeTest;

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

	@Inject(method = "<init>", at = @At("RETURN"))
	private void weft$findWanted(CallbackInfo info) {
		if (EntityIndex.ON) weft$wanted = Wanted.of(type, contextFreePredicates);
	}

	@ModifyArg(
			method = "addEntities",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerLevel;getEntities(Lnet/minecraft/world/level/entity/EntityTypeTest;Ljava/util/function/Predicate;Ljava/util/List;I)V")
	)
	private EntityTypeTest<Entity, ?> weft$askForTags(EntityTypeTest<Entity, ?> original) {
		return weft$wanted == null ? original : weft$wanted;
	}
}
