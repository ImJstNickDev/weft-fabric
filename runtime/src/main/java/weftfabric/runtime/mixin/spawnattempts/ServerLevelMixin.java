/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.spawnattempts;

import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import weftfabric.runtime.areas.Here;
import weftfabric.runtime.spawnattempts.SpawnWalk;

import net.minecraft.server.level.ServerLevel;

@Mixin(ServerLevel.class)
abstract class ServerLevelMixin implements SpawnWalk.Keeping {
	@Unique
	private @Nullable SpawnWalk weft$spawnWalk;

	@Override
	public SpawnWalk weft$spawnWalk() {
		Here here = Here.get();
		if (here != null && here.level() == (Object) this) return here.spawnWalk(this::weft$makeWalk);

		if (weft$spawnWalk == null) weft$spawnWalk = weft$makeWalk();
		return weft$spawnWalk;
	}

	@Unique
	private SpawnWalk weft$makeWalk() {
		return new SpawnWalk((ServerLevel) (Object) this, NaturalSpawnerInvoker::weft$mobsAt);
	}
}
