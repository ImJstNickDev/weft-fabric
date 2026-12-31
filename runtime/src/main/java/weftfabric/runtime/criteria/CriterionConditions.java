/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.criteria;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.JsonOps;
import it.unimi.dsi.fastutil.objects.Object2BooleanMaps;
import org.jetbrains.annotations.Nullable;

import net.minecraft.advancements.critereon.EntityPredicate;
import net.minecraft.advancements.critereon.GameTypePredicate;
import net.minecraft.advancements.critereon.MinMaxBounds;
import net.minecraft.advancements.critereon.PlayerPredicate;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.minecraft.world.level.storage.loot.predicates.LootItemEntityPropertyCondition;

/**
 * What is known about the conditions of one criterion. Exactly one of these holds:
 * {@code waitsFor} is not empty: the only condition is "the player has, or has not, these advancements", so the answer can
 * only change when the progress of one of them changes;
 * {@code shared} is not empty: all conditions only read the world, and equal conditions of other criteria have the same
 * answer as long as nothing happens in between;
 * both are empty: the criterion has to be asked every time.
 */
public record CriterionConditions(List<ResourceLocation> waitsFor, List<Shared> shared) {
	private static final CriterionConditions UNKNOWN = new CriterionConditions(List.of(), List.of());
	private static final Set<String> ONLY_READING = Set.of("minecraft:reference", "minecraft:value_check", "minecraft:entity_scores", "minecraft:entity_properties",
			"minecraft:location_check", "minecraft:time_check", "minecraft:weather_check", "minecraft:all_of", "minecraft:any_of", "minecraft:inverted");
	private static final Set<String> RANDOM_NUMBERS = Set.of("minecraft:uniform", "minecraft:binomial");

	/** A condition and its encoded form, because most condition classes cannot be compared directly. */
	public record Shared(String key, LootItemCondition condition) { }

	/** A trigger instance that remembers its own answer to {@link #of}. */
	public interface Remembering {
		CriterionConditions weft$conditions(HolderLookup.Provider registries);
	}

	public static CriterionConditions of(List<LootItemCondition> conditions, HolderLookup.Provider registries) {
		if (conditions.isEmpty()) return UNKNOWN;

		List<ResourceLocation> waitsFor = conditions.size() == 1 ? waitsFor(conditions.getFirst()) : List.of();
		if (!waitsFor.isEmpty()) return new CriterionConditions(waitsFor, List.of());

		DynamicOps<JsonElement> json = registries.createSerializationContext(JsonOps.INSTANCE);
		Shared[] shared = new Shared[conditions.size()];

		for (int i = 0; i < shared.length; i++) {
			LootItemCondition condition = conditions.get(i);
			Optional<JsonElement> encoded = LootItemCondition.DIRECT_CODEC.encodeStart(json, condition).result();
			if (encoded.isEmpty() || !onlyReads(encoded.get(), json, registries, new HashSet<>())) return UNKNOWN;

			shared[i] = new Shared(encoded.get().toString(), condition);
		}

		return new CriterionConditions(List.of(), List.of(shared));
	}

	private static List<ResourceLocation> waitsFor(LootItemCondition condition) {
		if (!(condition instanceof LootItemEntityPropertyCondition(Optional<EntityPredicate> asked, LootContext.EntityTarget target))
				|| target != LootContext.EntityTarget.THIS
				|| asked.isEmpty()
				|| !(asked.get().subPredicate().orElse(null) instanceof PlayerPredicate details)
				|| details.advancements().isEmpty()) {
			return List.of();
		}

		// Comparing with a predicate that has nothing else covers every other field.
		PlayerPredicate onlyAdvancements = new PlayerPredicate(MinMaxBounds.Ints.ANY, GameTypePredicate.ANY, List.of(), Object2BooleanMaps.emptyMap(),
				details.advancements(), Optional.empty(), Optional.empty());
		EntityPredicate onlyDetails = EntityPredicate.Builder.entity().subPredicate(details).build();
		return details.equals(onlyAdvancements) && asked.get().equals(onlyDetails) ? List.copyOf(details.advancements().keySet()) : List.of();
	}

	/** True if the condition neither draws random numbers nor runs code of a mod. */
	private static boolean onlyReads(JsonElement encoded, DynamicOps<JsonElement> json, HolderLookup.Provider registries, Set<ResourceLocation> visited) {
		if (encoded instanceof JsonArray list) {
			for (JsonElement element : list) {
				if (!onlyReads(element, json, registries, visited)) return false;
			}
		} else if (encoded instanceof JsonObject object) {
			String condition = text(object, "condition");
			if (condition != null && !ONLY_READING.contains(condition)) return false;
			if (condition != null && condition.equals("minecraft:reference") && !referenceOnlyReads(text(object, "name"), json, registries, visited)) return false;

			// The type of an entity, a number or a part of an entity check. Mods can add their own numbers and checks.
			String type = text(object, "type");
			if (type != null && (RANDOM_NUMBERS.contains(type) || !type.startsWith("minecraft:") && !type.startsWith("#"))) return false;

			// Checks of item components, which mods can add as well.
			if (object.has("predicates")) return false;

			for (Map.Entry<String, JsonElement> entry : object.entrySet()) {
				if (!onlyReads(entry.getValue(), json, registries, visited)) return false;
			}
		}

		return true;
	}

	private static boolean referenceOnlyReads(@Nullable String name, DynamicOps<JsonElement> json, HolderLookup.Provider registries, Set<ResourceLocation> visited) {
		ResourceLocation id = name == null ? null : ResourceLocation.tryParse(name);
		if (id == null) return false;
		if (!visited.add(id)) return true;

		// A missing one makes vanilla log a warning every time.
		return registries.get(ResourceKey.create(Registries.PREDICATE, id))
				.flatMap(target -> LootItemCondition.DIRECT_CODEC.encodeStart(json, target.value()).result())
				.filter(target -> onlyReads(target, json, registries, visited))
				.isPresent();
	}

	private static @Nullable String text(JsonObject object, String key) {
		return object.get(key) instanceof JsonPrimitive value && value.isString() ? value.getAsString() : null;
	}
}
