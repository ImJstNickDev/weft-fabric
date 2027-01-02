/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.probe;

import java.util.HashSet;
import java.util.Set;

import net.minecraft.server.level.ServerPlayer;

/**
 * Breaks off the turn of a fake player in the middle. Carpet swallows such an exception while the player does what a command
 * told him to do ("/player NAME dropStack interval 10"), and the server goes on as if nothing had happened.
 */
public final class Stumble {
	/** The names of those who are going to. */
	private static final Set<String> NEXT = new HashSet<>();

	private Stumble() {
	}

	static void prepare(String player) {
		NEXT.add(player);
	}

	/** Called when the player no longer has the item and it is already in the world. */
	public static void afterDrop(ServerPlayer player) {
		if (NEXT.remove(player.getScoreboardName())) {
			throw new NullPointerException("weft-testkit: this exception is part of a test");
		}
	}
}
