/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.entityindex;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Predicate;

import org.jetbrains.annotations.Nullable;

import net.minecraft.commands.arguments.selector.EntitySelectorParser;
import net.minecraft.commands.arguments.selector.options.EntitySelectorOptions;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.entity.EntityTypeTest;

/**
 * The part of an entity selector that an index can answer: type and scoreboard tags.
 *
 * <p>It takes the place of the type in the vanilla call, so code that knows nothing about the index gets the same entities.
 *
 * @param group an entity type tag, as in {@code type=#minecraft:undead}
 */
public record Wanted(@Nullable EntityType<?> type, @Nullable TagKey<EntityType<?>> group, List<String> with, List<String> without)
		implements EntityTypeTest<Entity, Entity> {
	/** The option {@code tag=}. */
	public record TagCondition(String tag, boolean inverted) implements Predicate<Entity> {
		@Override
		public boolean test(Entity entity) {
			return (tag.isEmpty() ? entity.getTags().isEmpty() : entity.getTags().contains(tag)) != inverted;
		}
	}

	/** The option {@code type=#}. */
	public record GroupCondition(TagKey<EntityType<?>> group, boolean inverted) implements Predicate<Entity> {
		@Override
		public boolean test(Entity entity) {
			return entity.getType().is(group) != inverted;
		}
	}

	/** An option that may draw random numbers or run code of a mod, so it has to see every entity that vanilla shows it. */
	public record Unknown(Predicate<Entity> original) implements Predicate<Entity> {
		@Override
		public boolean test(Entity entity) {
			return original.test(entity);
		}
	}

	public static Wanted ofType(EntityType<?> type) {
		return new Wanted(type, null, List.of(), List.of());
	}

	/** Null if there is nothing more to it than the type. */
	public static @Nullable Wanted of(EntityTypeTest<Entity, ?> test, List<Predicate<Entity>> conditions) {
		TagKey<EntityType<?>> group = null;
		Set<String> with = new TreeSet<>();
		Set<String> without = new TreeSet<>();

		for (Predicate<Entity> condition : conditions) {
			if (condition instanceof TagCondition(String tag, boolean inverted)) {
				if (!tag.isEmpty()) (inverted ? without : with).add(tag);
			} else if (condition instanceof GroupCondition(TagKey<EntityType<?>> asked, boolean inverted)) {
				if (!inverted && group == null) group = asked;
			} else if (!onlyReads(condition)) {
				break;
			}
		}

		if (group == null && with.isEmpty() && without.isEmpty()) return null;

		EntityType<?> type = test instanceof EntityType<?> known ? known : null;
		return new Wanted(type, group, new ArrayList<>(with), new ArrayList<>(without));
	}

	/** The conditions that an entity found with this still has to fulfil. */
	public List<Predicate<Entity>> others(List<Predicate<Entity>> conditions) {
		List<Predicate<Entity>> others = new ArrayList<>();
		boolean certain = true;

		for (Predicate<Entity> condition : conditions) {
			certain &= onlyReads(condition);
			if (!certain || !covers(condition)) others.add(condition);
		}

		return others;
	}

	private boolean covers(Predicate<Entity> condition) {
		if (condition instanceof TagCondition(String tag, boolean inverted)) return !tag.isEmpty();

		return condition instanceof GroupCondition(TagKey<EntityType<?>> asked, boolean inverted) && !inverted && asked.equals(group);
	}

	/** True for the conditions that vanilla itself offers, except the two that are wrapped in {@link Unknown}. */
	public static boolean onlyReads(Predicate<Entity> condition) {
		if (condition instanceof TagCondition || condition instanceof GroupCondition) return true;

		Class<?> host = condition.getClass().getNestHost();
		return host == EntitySelectorParser.class || host == EntitySelectorOptions.class;
	}

	public boolean fitsType(EntityType<?> candidate) {
		return (type == null || candidate == type) && (group == null || candidate.is(group));
	}

	public boolean fitsTags(Set<String> tags) {
		for (int i = 0; i < with.size(); i++) {
			if (!tags.contains(with.get(i))) return false;
		}

		for (int i = 0; i < without.size(); i++) {
			if (tags.contains(without.get(i))) return false;
		}

		return true;
	}

	@Override
	public @Nullable Entity tryCast(Entity entity) {
		return fitsType(entity.getType()) && fitsTags(entity.getTags()) ? entity : null;
	}

	@Override
	public Class<? extends Entity> getBaseClass() {
		return Entity.class;
	}
}
