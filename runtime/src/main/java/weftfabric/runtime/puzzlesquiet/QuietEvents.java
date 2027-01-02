/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.puzzlesquiet;

import java.util.Map;

import org.jetbrains.annotations.Nullable;
import weftfabric.launch.Features;
import weftfabric.runtime.Verify;

import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;

import net.fabricmc.loader.api.FabricLoader;

/**
 * Puzzles Lib tells its listeners about the start and the end of every entity's turn and about every look at a living
 * entity, through a proxy that packs the arguments into an array. The few listeners there are do nothing for nearly all
 * entities. Here their conditions are asked first. With any other listener nothing is left out.
 */
public final class QuietEvents {
	private static final String FEATURE = "puzzleslib-quiet";
	private static final boolean ON = Features.isOn(FEATURE);
	public static final @Nullable Verify VERIFY = Features.isVerified(FEATURE) ? Verify.of(FEATURE) : null;
	private static final String EVENTS = "fuzs.puzzleslib.api.event.v1.entity.";
	private static final KnownListeners KNOWN = new KnownListeners(Map.of(
			"fuzs.vehicleupgrade.VehicleUpgrade", new KnownListeners.Mod("vehicleupgrade", "21.10.2"), // start
			"fuzs.convenienteffects.ConvenientEffects", new KnownListeners.Mod("convenienteffects", "21.10.1"), // end and look
			"fuzs.sneakycurses.SneakyCurses", new KnownListeners.Mod("sneakycurses", "21.10.0"), // end
			"fuzs.alltheheads.AllTheHeads", new KnownListeners.Mod("alltheheads", "21.10.1") // look
	), id -> FabricLoader.getInstance().getModContainer(id).map(mod -> mod.getMetadata().getVersion().getFriendlyString()).orElse(""));

	private static volatile boolean startKnown;
	private static volatile boolean endKnown;
	private static volatile boolean lookKnown;

	private QuietEvents() { }

	/** Called with all listeners of an event whenever one is added. */
	public static void listenersChanged(Class<?> event, Object[] listeners) {
		if (!ON) return;

		switch (event.getName()) {
		case EVENTS + "EntityTickEvents$Start" -> startKnown = KNOWN.areAll(listeners);
		case EVENTS + "EntityTickEvents$End" -> endKnown = KNOWN.areAll(listeners);
		case EVENTS + "living.CalculateLivingVisibilityCallback" -> lookKnown = KNOWN.areAll(listeners);
		default -> { }
		}
	}

	/** Vehicle Upgrade lets animals with a rider swim. */
	public static boolean isStartQuiet(Entity entity) {
		return startKnown && !entity.isVehicle();
	}

	/** Convenient Effects puts out who resists fire, Sneaky Curses reveals curses once a minute. */
	public static boolean isEndQuiet(Entity entity) {
		return endKnown && entity.tickCount % 1200 != 0 && !(entity instanceof LivingEntity living && living.hasEffect(MobEffects.FIRE_RESISTANCE));
	}

	/** Convenient Effects makes blind mobs see less, All The Heads hides who wears the head of the mob that looks. */
	public static boolean isLookQuiet(LivingEntity seen, @Nullable Entity looking) {
		if (!lookKnown || looking instanceof Mob mob && mob.hasEffect(MobEffects.BLINDNESS)) return false;

		ItemStack head = seen.getItemBySlot(EquipmentSlot.HEAD);
		return head.isEmpty() || HeadType.COMPONENT == null || !head.has(HeadType.COMPONENT);
	}

	/** Looked up when somebody looks for the first time, long after all registries are complete. */
	private static final class HeadType {
		private static final @Nullable DataComponentType<?> COMPONENT = BuiltInRegistries.DATA_COMPONENT_TYPE.getValue(ResourceLocation.fromNamespaceAndPath("alltheheads", "head_type"));
	}
}
