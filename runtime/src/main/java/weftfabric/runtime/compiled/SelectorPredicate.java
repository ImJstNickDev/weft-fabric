/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.compiled;

import java.util.function.Predicate;

import org.jetbrains.annotations.Nullable;

import net.minecraft.advancements.critereon.EntityPredicate;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.ReloadableServerRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.minecraft.world.level.storage.loot.predicates.LootItemEntityPropertyCondition;

/**
 * The option {@code predicate=} of a selector. The game searches the predicate and makes a loot context for every entity.
 * Most predicates only ask for properties of the entity, and those are asked directly.
 */
public final class SelectorPredicate implements Predicate<Entity> {
	/** @param properties null if the predicate asks for something else */
	private record Found(ReloadableServerRegistries.Holder registries, @Nullable EntityPredicate properties) { }

	private final Predicate<Entity> original;
	private final ResourceKey<LootItemCondition> name;
	private final boolean inverted;
	private @Nullable Found found;

	public SelectorPredicate(Predicate<Entity> original, ResourceKey<LootItemCondition> name, boolean inverted) {
		this.original = original;
		this.name = name;
		this.inverted = inverted;
	}

	@Override
	public boolean test(Entity entity) {
		if (!(entity.level() instanceof ServerLevel level)) return original.test(entity);

		EntityPredicate properties = find(level.getServer().reloadableRegistries());
		if (properties == null) return original.test(entity);

		boolean ours = properties.matches(level, entity.position(), entity) != inverted;
		if (CompiledFunctions.VERIFY == null) return ours;

		return CompiledFunctions.VERIFY.compare(original.test(entity), ours, () -> name.location() + " on " + entity);
	}

	/** A reload makes new registries. */
	private @Nullable EntityPredicate find(ReloadableServerRegistries.Holder registries) {
		Found last = found;

		if (last == null || last.registries != registries) {
			LootItemCondition condition = registries.lookup().get(name).map(Holder::value).orElse(null);
			boolean known = condition instanceof LootItemEntityPropertyCondition asks && asks.entityTarget() == LootContext.EntityTarget.THIS;
			found = last = new Found(registries, known ? ((LootItemEntityPropertyCondition) condition).predicate().orElse(null) : null);
		}

		return last.properties;
	}
}
