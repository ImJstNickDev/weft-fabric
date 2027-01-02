/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.keptcounts;

import java.util.Map;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.LocalMobCapCalculator;

/** Only used in verify mode. */
@Mixin(LocalMobCapCalculator.class)
public interface LocalMobCapCalculatorAccessor {
	@Accessor("playerMobCounts")
	Map<ServerPlayer, ?> weft$playerMobCounts();
}
