/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.areas;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

import net.minecraft.world.entity.ai.village.poi.PoiRecord;

@Mixin(PoiRecord.class)
interface TablesPoiRecordInvoker {
	@Invoker("acquireTicket")
	boolean weft$acquireTicket();
}
