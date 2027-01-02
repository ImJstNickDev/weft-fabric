/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.readahead;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import weftfabric.runtime.readahead.ReadAhead;

import net.minecraft.network.syncher.SynchedEntityData;

@Mixin(SynchedEntityData.class)
abstract class SynchedEntityDataMixin implements ReadAhead.OfList {
	@Shadow
	@Final
	private SynchedEntityData.DataItem<?>[] itemsById;

	@Override
	public int weft$read() {
		int dirty = 0;

		for (SynchedEntityData.DataItem<?> item : itemsById) {
			if (item.isDirty()) dirty++;
		}

		return dirty;
	}
}
