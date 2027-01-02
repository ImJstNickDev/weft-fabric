/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.rest;

import org.jetbrains.annotations.Nullable;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Where a mob is, and the one or two sections with the blocks around it. */
class Place {
	/** The game makes a new box whenever it sets a position or a size, and a new position if it is another one. */
	@Nullable AABB box;
	@Nullable Vec3 position;
	/** Twice the same if all blocks are in one. Null if the mob has not looked around. */
	private @Nullable KnownSection first, second;
	private int firstStamp, secondStamp;

	final void arrive(AABB box, Vec3 position) {
		this.box = box;
		this.position = position;
		first = null;
		second = null;
	}

	final void watch(KnownSection first, KnownSection second) {
		this.first = first;
		this.second = second;
		firstStamp = first.weft$stamp();
		secondStamp = second.weft$stamp();
	}

	final boolean isAt(AABB box, Vec3 position) {
		return this.box == box && this.position == position;
	}

	/** Whether no block of the sections has changed since. */
	final boolean isUnchanged() {
		return first != null && first.weft$stamp() == firstStamp && second.weft$stamp() == secondStamp;
	}
}
