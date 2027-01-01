/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.mistakes;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.world.entity.Entity;

/** What falls out of a container waits here until the block is gone and its neighbours know it. */
public final class LateDrops {
	public static final List<Entity> WAITING = new ArrayList<>();
	/** How many blocks are being changed, one inside the other. */
	public static int changes;

	private LateDrops() { }

	public static void letGo() {
		List<Entity> drops = List.copyOf(WAITING);
		WAITING.clear();
		drops.forEach(drop -> drop.level().addFreshEntity(drop));
	}
}
