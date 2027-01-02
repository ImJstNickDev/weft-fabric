/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.structures;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import weftfabric.runtime.areas.Access;
import weftfabric.runtime.structures.StructureStarts;

import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.StructureAccess;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;

@Mixin(StructureManager.class)
abstract class StructureManagerMixin {
	@Shadow
	@Final
	private LevelAccessor level;

	@WrapOperation(method = "fillStartsForStructure", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/LevelAccessor;getChunk(IILnet/minecraft/world/level/chunk/status/ChunkStatus;)Lnet/minecraft/world/level/chunk/ChunkAccess;"))
	private @Nullable ChunkAccess weft$loadOnlyUnknown(LevelAccessor level, int x, int z, ChunkStatus status, Operation<ChunkAccess> original, @Local(argsOnly = true) Structure structure, @Share("kept") LocalRef<StructureStart> kept) {
		StructureStart start = level instanceof StructureStarts.Keeping keeping ? keeping.weft$structureStarts().find(structure, ChunkPos.asLong(x, z)) : null;
		kept.set(start);
		return start == null || StructureStarts.asksAlways() ? original.call(level, x, z, status) : null;
	}

	@WrapOperation(method = "fillStartsForStructure", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/StructureManager;getStartForStructure(Lnet/minecraft/core/SectionPos;Lnet/minecraft/world/level/levelgen/structure/Structure;Lnet/minecraft/world/level/chunk/StructureAccess;)Lnet/minecraft/world/level/levelgen/structure/StructureStart;"))
	private @Nullable StructureStart weft$useKept(StructureManager manager, SectionPos pos, Structure structure, @Nullable StructureAccess chunk, Operation<StructureStart> original, @Share("kept") LocalRef<StructureStart> kept) {
		StructureStart ours = kept.get();
		if (chunk == null) return ours;

		StructureStart start = original.call(manager, pos, structure, chunk);
		if (ours != null) return StructureStarts.compare(ours, start, structure);

		boolean complete = chunk instanceof ChunkAccess whole && whole.getPersistedStatus() == ChunkStatus.FULL;
		if (complete && level instanceof StructureStarts.Keeping keeping) keeping.weft$structureStarts().keep(structure, pos.chunk().toLong(), start);
		return start;
	}

	/** The references are the same for every stage of a chunk, and a complete one is found faster. */
	@WrapOperation(method = "getAllStructuresAt", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/LevelAccessor;getChunk(IILnet/minecraft/world/level/chunk/status/ChunkStatus;)Lnet/minecraft/world/level/chunk/ChunkAccess;"))
	private ChunkAccess weft$askCompleteChunk(LevelAccessor level, int x, int z, ChunkStatus status, Operation<ChunkAccess> original) {
		ChunkAccess complete = level instanceof ServerLevel server ? Access.chunkWithFinals(server, x, z) : null;
		if (complete != null && !StructureStarts.asksAlways()) return complete;

		ChunkAccess chunk = original.call(level, x, z, status);
		if (complete != null) StructureStarts.compareReferences(complete, chunk);
		return chunk;
	}
}
