/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.structuremobs;

import java.util.EnumMap;
import java.util.Map;

import it.unimi.dsi.fastutil.longs.LongSet;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import weftfabric.runtime.structuremobs.StructureMobs;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.structure.Structure;

@Mixin(ChunkAccess.class)
abstract class ChunkAccessMixin implements StructureMobs.Keeping {
	@Unique
	private @Nullable Map<MobCategory, Map<Structure, LongSet>> weft$withMobs;

	@Shadow
	public abstract Map<Structure, LongSet> getAllReferences();

	@Override
	public Map<Structure, LongSet> weft$structuresWithMobs(MobCategory category, ServerLevel level) {
		if (weft$withMobs == null) weft$withMobs = new EnumMap<>(MobCategory.class);

		Map<Structure, LongSet> known = weft$withMobs.get(category);

		if (known == null) {
			known = StructureMobs.choose(getAllReferences(), category, level);
			weft$withMobs.put(category, known);
		}

		return known;
	}

	@Inject(method = {"addReferenceForStructure", "setAllReferences"}, at = @At("RETURN"))
	private void weft$forget(CallbackInfo info) {
		weft$withMobs = null;
	}
}
