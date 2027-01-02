/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.ingame.visible;

import net.fabricmc.fabric.api.networking.v1.EntityTrackingEvents;

/**
 * A mod that has an error when a player begins to see a certain entity. There is no test for a mod that removes another
 * entity at this moment: the loop of the game then ends with an error as well, because its map cannot stand that.
 */
final class Errors {
	/** How often it happened, in both copies together. */
	static int count;
	private static int id = -1;
	private static int viewer;

	static final class Wanted extends RuntimeException { }

	private Errors() { }

	static void register() {
		EntityTrackingEvents.START_TRACKING.register((entity, player) -> {
			if (entity.getId() != id || viewer >= 0 && player.getId() != viewer) return;
			count++;
			throw new Wanted();
		});
	}

	/** With -1 for a player the next one who begins to see the entity. */
	static void failAt(int entity, int player) {
		id = entity;
		viewer = player;
	}
}
