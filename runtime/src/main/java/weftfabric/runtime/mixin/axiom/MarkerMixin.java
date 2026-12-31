/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.axiom;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import weftfabric.runtime.axiom.MarkerWatch;

import net.minecraft.world.entity.Marker;

@Mixin(Marker.class)
abstract class MarkerMixin implements MarkerWatch.Watched {
	@Unique
	private final MarkerWatch.State weft$state = new MarkerWatch.State();

	@Override
	public MarkerWatch.State weft$state() {
		return weft$state;
	}
}
