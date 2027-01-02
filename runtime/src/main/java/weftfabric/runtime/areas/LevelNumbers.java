/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.areas;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import weftfabric.runtime.mixin.areas.ContextLevelAccessor;

import net.minecraft.server.level.ServerLevel;

/**
 * The numbers that a level gives away one after the other. While areas run each of them counts for itself, and whenever all
 * stand the level goes on behind the area that came furthest.
 *
 * <p>So two scheduled ticks can have the same number, but only in different areas. The number decides which of two ticks in the
 * same chunk comes first, and there it always rises: nobody starts behind a number that has been given away before.
 */
final class LevelNumbers {
	private final ServerLevel level;
	private final AtomicInteger entities;

	/** @param entities gives every new entity of the game its number */
	LevelNumbers(ServerLevel level, AtomicInteger entities) {
		this.level = level;
		this.entities = entities;
	}

	/** They are about to run. */
	void lend(List<Here> areas) {
		long subTick = ((ContextLevelAccessor) level).weft$subTickCount();

		for (Here here : areas) {
			here.subTick = subTick;
			here.entityNumbers.prepare(entities);
		}
	}

	/** All stand. Can be said twice. */
	void takeBack(List<Here> areas) {
		ContextLevelAccessor numbers = (ContextLevelAccessor) level;
		long subTick = numbers.weft$subTickCount();
		for (Here here : areas) subTick = Math.max(subTick, here.subTick);
		numbers.weft$setSubTickCount(subTick);
	}
}
