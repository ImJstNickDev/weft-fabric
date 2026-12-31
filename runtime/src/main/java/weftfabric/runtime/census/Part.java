/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.census;

/** A part of the server thread's time that belongs to no dimension. */
public enum Part {
	/** Data pack functions that the game starts: on every tick, on a schedule, as a reward. */
	FUNCTIONS("functions", false),
	/** The advancement trigger that fires for every player on every tick. */
	CRITERIA("criteria", false),
	/** Connections and chunk sending. */
	NETWORK("network", false),
	/** Both halves of a player's tick: among the entities and in the connection phase. */
	PLAYERS("player_ticks", true),
	SAVING("saving", false),
	/** What is left of the tick. */
	REST("rest", false),
	/** Packets of players. Vanilla handles them between two ticks. */
	PACKETS("packets", false),
	/** Work that was handed to the server thread, for example by chunk loading. Also between two ticks. */
	TASKS("tasks", false),
	WAITING("waiting", false);

	static final int COUNT = values().length;

	final String column;
	/** Whether the time is spent at one place in the world. */
	final boolean local;

	Part(String column, boolean local) {
		this.column = column;
		this.local = local;
	}

	/** The part that a section of vanilla's profiler belongs to. */
	public static Part ofSection(String name) {
		return switch (name) {
		case "commandFunctions" -> FUNCTIONS;
		case "connection", "players", "send chunks" -> NETWORK;
		default -> REST;
		};
	}

	boolean isInTick() {
		return ordinal() <= REST.ordinal();
	}
}
