/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.askedchunks;

import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.TicketType;

/**
 * Whoever asks for a chunk that is not there makes the server wait until it has come from the disk. The game lets go of
 * it one tick later, but only if the server has time left. So a pipe that ends in such a chunk, or a structure that begins
 * in it, stops a server with spare time again and again, and a busy one only once.
 *
 * <p>Here a chunk that had to be loaded twice within ten seconds stays until nobody has asked for ten seconds, as if the
 * server had been busy. It is loaded no further than the question needed, so nothing in it ticks.
 */
public final class AskedChunks {
	private static final int TICKS = 200;
	private static final int MOST = 4096;
	/** Loads, does not tick, and may run out before the chunk is there, like the ticket of the game for a question. */
	private static final TicketType STAYS = new TicketType(TICKS, TicketType.FLAG_LOADING | TicketType.FLAG_CAN_EXPIRE_IF_UNLOADED);

	/** When a chunk had to be loaded for the last time. */
	private final Long2IntOpenHashMap loaded = new Long2IntOpenHashMap();

	/** Called when a chunk has to be loaded for a question. Returns true if that happened a short while ago as well. */
	public boolean isAskedAgain(long chunk, int now) {
		if (loaded.size() >= MOST) loaded.values().removeIf(tick -> now - tick > TICKS);

		boolean again = loaded.containsKey(chunk) && now - loaded.get(chunk) <= TICKS;
		loaded.put(chunk, now);
		return again;
	}

	/** The game wants every type to have a name. Called while the registries are being filled. */
	public static void register() {
		Registry.register(BuiltInRegistries.TICKET_TYPE, ResourceLocation.fromNamespaceAndPath("weft-fabric", "asked"), STAYS);
	}

	public static TicketType type() {
		return STAYS;
	}
}
