/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.templates;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import weftfabric.runtime.templates.StructureTemplates;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.chunk.PalettedContainerFactory;
import net.minecraft.world.level.chunk.storage.SerializableChunkData;

@Mixin(SerializableChunkData.class)
abstract class SerializableChunkDataMixin {
	/** The game takes apart what a chunk saved on another thread. Only the pieces of structures are made on the server thread. */
	@Inject(method = "parse", at = @At("RETURN"))
	private static void weft$readTemplates(LevelHeightAccessor height, PalettedContainerFactory factory, CompoundTag saved, CallbackInfoReturnable<SerializableChunkData> info) {
		SerializableChunkData data = info.getReturnValue();
		if (data != null && height instanceof ServerLevel level) StructureTemplates.readAhead(level, data.structureData().getCompoundOrEmpty("starts"));
	}
}
