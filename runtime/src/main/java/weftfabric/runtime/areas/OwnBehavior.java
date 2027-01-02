/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.areas;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.behavior.OneShot;

/**
 * All armadillos share one object for what they do after they have rolled up, and all wardens one for not digging. It also
 * holds whether it runs at the moment. In the game that is never the case when the next mob asks, but with areas side by side a
 * mob would leave it out because of another one. So every brain gets a status of its own.
 */
public final class OwnBehavior<E extends LivingEntity> extends OneShot<E> {
	private final OneShot<E> shared;

	public OwnBehavior(OneShot<E> shared) {
		this.shared = shared;
	}

	@Override
	public boolean trigger(ServerLevel level, E mob, long time) {
		return shared.trigger(level, mob, time);
	}

	@Override
	public String debugString() {
		return shared.debugString();
	}
}
