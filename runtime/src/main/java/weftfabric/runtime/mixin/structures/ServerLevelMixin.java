/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.structures;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import weftfabric.runtime.structures.StructureStarts;

import net.minecraft.server.level.ServerLevel;

@Mixin(ServerLevel.class)
abstract class ServerLevelMixin implements StructureStarts.Keeping {
	@Unique
	private final StructureStarts weft$structureStarts = new StructureStarts((ServerLevel) (Object) this);

	@Override
	public StructureStarts weft$structureStarts() {
		return weft$structureStarts;
	}
}
