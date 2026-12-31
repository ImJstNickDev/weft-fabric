/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.census;

/** A part of the tick of one dimension. */
public enum LevelPart {
	SCHEDULED_TICKS("scheduled_ticks", true),
	/** Mob spawning, thunder, random ticks. */
	CHUNK_TICKS("chunk_ticks", true),
	BLOCK_EVENTS("block_events", true),
	ENTITIES("entities", true),
	BLOCK_ENTITIES("block_entities", true),
	/** Tickets, loading, unloading, and sending changes of blocks and entities. */
	CHUNK_SOURCE("chunk_source", false),
	OTHER("other", false);

	static final int COUNT = values().length;

	final String column;
	/** Whether the time is spent at one place in the world. */
	final boolean local;

	LevelPart(String column, boolean local) {
		this.column = column;
		this.local = local;
	}

	/** The part that a section of vanilla's profiler belongs to. */
	public static LevelPart ofSection(String name) {
		return switch (name) {
		case "tickPending", "blockTicks", "fluidTicks" -> SCHEDULED_TICKS;
		case "chunkSource" -> CHUNK_SOURCE;
		case "blockEvents" -> BLOCK_EVENTS;
		case "entities", "dragonFight" -> ENTITIES;
		case "blockEntities" -> BLOCK_ENTITIES;
		default -> OTHER;
		};
	}
}
