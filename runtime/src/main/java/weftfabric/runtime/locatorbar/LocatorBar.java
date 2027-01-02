/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.locatorbar;

import java.util.Set;
import java.util.function.BiConsumer;

import org.jetbrains.annotations.Nullable;
import weftfabric.launch.Features;
import weftfabric.runtime.Verify;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.waypoints.WaypointTransmitter;

/**
 * A step of a player makes the game go through all others twice and through all who are shown once, and for each pair it
 * asks whether there is a locator bar at all. Here this happens once per tick for those who have moved, if there is one.
 *
 * <p>The idea is from Weft (weft/state/Waypoints.java, GPL-3.0).
 */
public final class LocatorBar {
	private static final String FEATURE = "locator-bar";
	private static final @Nullable Verify VERIFY = Features.isVerified(FEATURE) ? Verify.of(FEATURE) : null;

	private LocatorBar() { }

	/** A level, as far as it knows who is shown to whom: ServerWaypointManager. */
	public interface Shown {
		void weft$tick(ServerLevel level);
	}

	/** Returns whether the game goes on with a step. In verify mode it does, and without the rule nothing may come of it. */
	public static boolean isStepNeeded(Entity entity, boolean isNobodyShown) {
		if (VERIFY == null) return false;
		if (!isOn((ServerLevel) entity.level())) VERIFY.compare(isNobodyShown, true, () -> "somebody is shown without the rule, after a step of " + entity);
		return true;
	}

	public static void tick(ServerLevel level, Moves moves, Set<ServerPlayer> players, Set<WaypointTransmitter> shown, BiConsumer<ServerPlayer, WaypointTransmitter> update) {
		if (VERIFY != null) return;

		if (isOn(level)) {
			moves.tick(players, shown, who -> ((Entity) who).position(), update);
		} else {
			moves.forget();
		}
	}

	private static boolean isOn(ServerLevel level) {
		return level.getServer().getGameRules().getBoolean(GameRules.RULE_LOCATOR_BAR);
	}
}
