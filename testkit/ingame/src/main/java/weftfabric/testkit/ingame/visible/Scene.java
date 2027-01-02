/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.ingame.visible;

import java.util.Set;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import it.unimi.dsi.fastutil.objects.ReferenceOpenHashSet;

import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;

/** What the mixins of the test have to know. Only for the server thread. */
public final class Scene {
	/** The levels in which the game asks every entity, as it does without weft-fabric. */
	static final Set<ChunkMap> ORIGINAL = new ReferenceOpenHashSet<>();
	/** Entity and player, for a mod that hides players or entities. */
	private static final LongSet HIDDEN = new LongOpenHashSet();
	private static int shortcuts;
	private static int leftOut;

	private Scene() { }

	public static boolean isOriginal(ChunkMap level) {
		return ORIGINAL.contains(level);
	}

	public static void countShortcut() {
		shortcuts++;
	}

	static int shortcuts() {
		return shortcuts;
	}

	public static void countLeftOut(int entities) {
		leftOut += entities;
	}

	static int leftOut() {
		return leftOut;
	}

	public static boolean isHidden(Entity entity, ServerPlayer player) {
		return !HIDDEN.isEmpty() && HIDDEN.contains(pair(entity.getId(), player.getId()));
	}

	/** Hides the entity from the player, or shows it again. */
	static void switchHidden(int entity, int player) {
		long pair = pair(entity, player);
		if (!HIDDEN.remove(pair)) HIDDEN.add(pair);
	}

	private static long pair(int entity, int player) {
		return (long) entity << 32 | player;
	}
}
