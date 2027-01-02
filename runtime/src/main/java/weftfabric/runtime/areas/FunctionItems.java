/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.areas;

import java.util.Collection;

import it.unimi.dsi.fastutil.objects.ReferenceOpenHashSet;
import it.unimi.dsi.fastutil.objects.ReferenceSet;

import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.TypedDataComponent;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.ConditionalEffect;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.TargetedConditionalEffect;
import net.minecraft.world.item.enchantment.effects.AllOf;
import net.minecraft.world.item.enchantment.effects.RunFunction;

/** Knows which items call a function of a data pack. Only enchantments do that, and they never change while the server runs. */
final class FunctionItems {
	private final ReferenceSet<Enchantment> enchantments = new ReferenceOpenHashSet<>();

	FunctionItems(RegistryAccess registries) {
		for (Enchantment enchantment : registries.lookupOrThrow(Registries.ENCHANTMENT)) {
			for (TypedDataComponent<?> effect : enchantment.effects()) {
				if (callsFunction(effect.value())) enchantments.add(enchantment);
			}
		}
	}

	private static boolean callsFunction(Object effect) {
		return switch (effect) {
		case RunFunction function -> true;
		case ConditionalEffect<?> conditional -> callsFunction(conditional.effect());
		case TargetedConditionalEffect<?> targeted -> callsFunction(targeted.effect());
		case AllOf.EntityEffects several -> callsFunction(several.effects());
		case AllOf.LocationBasedEffects several -> callsFunction(several.effects());
		case Collection<?> several -> several.stream().anyMatch(FunctionItems::callsFunction);
		default -> false;
		};
	}

	boolean contains(ItemStack item) {
		if (enchantments.isEmpty() || !item.isEnchanted()) return false;

		for (Holder<Enchantment> enchantment : item.getEnchantments().keySet()) {
			if (enchantments.contains(enchantment.value())) return true;
		}

		return false;
	}

	/** Whether there is no such item at all. */
	boolean isEmpty() {
		return enchantments.isEmpty();
	}
}
