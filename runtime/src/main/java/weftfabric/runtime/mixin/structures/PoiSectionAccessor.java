/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.structures;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.world.entity.ai.village.poi.PoiSection;

@Mixin(PoiSection.class)
public interface PoiSectionAccessor {
	@Accessor("isValid")
	boolean weft$isValid();
}
