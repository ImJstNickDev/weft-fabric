/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.idle;

import java.util.function.Consumer;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Interaction;
import net.minecraft.world.entity.Marker;

/** Never executed, see docs/architecture.md. */
final class Skipped {
	private Skipped() { }

	static void methods(ServerLevel level, Consumer<Entity> turn, Marker marker, Interaction interaction) {
		level.guardEntityTick(turn, marker);
		level.tickNonPassenger(marker);
		marker.tick();
		interaction.tick();
	}
}
