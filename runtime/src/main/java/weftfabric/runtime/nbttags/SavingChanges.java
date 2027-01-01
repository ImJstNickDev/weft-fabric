/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.nbttags;

import java.util.List;

import weftfabric.runtime.mixin.nbttags.AbstractVillagerAccessor;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.npc.AbstractVillager;

/**
 * Vanilla saves an entity to compare it with a pattern. Nearly always that changes nothing, but whoever answers without
 * saving has to look here first. Two things are known, in the game and in the mods of the pack:
 *
 * <ul>
 * <li>A villager or trader that has no offers gets them when somebody asks for them, and that takes random numbers. Saving
 * him asks for them. Otherwise he would get them later than in vanilla, and different ones.
 * <li>A backpack that a player wears, see {@link WornBackpack}.
 * </ul>
 */
final class SavingChanges {
	private SavingChanges() { }

	/** True if the entity or something that is saved with it has to be saved once more the way vanilla does it. */
	static boolean anything(Entity entity) {
		if (!(entity instanceof ServerPlayer player)) return isMerchantWithoutOffersIn(entity);

		// A player is saved together with the vehicle and everybody in it.
		return WornBackpack.isOutOfDate(player) || isMerchantWithoutOffersIn(player.getRootVehicle());
	}

	private static boolean isMerchantWithoutOffersIn(Entity entity) {
		if (entity instanceof AbstractVillager && ((AbstractVillagerAccessor) entity).weft$getOffers() == null) return true;
		if (!entity.isVehicle()) return false;

		List<Entity> passengers = entity.getPassengers();

		for (int i = 0; i < passengers.size(); i++) {
			if (isMerchantWithoutOffersIn(passengers.get(i))) return true;
		}

		return false;
	}
}
