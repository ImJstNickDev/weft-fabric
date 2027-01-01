/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.ingame.visible;

import net.minecraft.world.entity.Entity;

import net.fabricmc.fabric.api.networking.v1.EntityTrackingEvents;

/**
 * A mod that has an error when a player begins or ends to see a certain entity. There is no test for a mod that removes
 * another entity at this moment: the loop of the game then ends with an error as well, because its map cannot stand that.
 */
final class Errors {
	/** How often it happened, in both copies together. */
	static int count;
	private static int id = -1;

	static final class Wanted extends RuntimeException { }

	private Errors() { }

	static void register() {
		EntityTrackingEvents.START_TRACKING.register((entity, player) -> throwAt(entity));
		EntityTrackingEvents.STOP_TRACKING.register((entity, player) -> throwAt(entity));
	}

	private static void throwAt(Entity entity) {
		if (entity.getId() != id) return;
		count++;
		throw new Wanted();
	}

	static void failAt(int entity) {
		id = entity;
	}
}
