/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.structuremobs;

import java.lang.reflect.Field;
import java.util.LinkedHashMap;
import java.util.Map;

import com.mojang.logging.LogUtils;
import it.unimi.dsi.fastutil.longs.LongSet;
import org.jetbrains.annotations.Nullable;
import weftfabric.launch.Features;
import weftfabric.runtime.Verify;
import weftfabric.runtime.spawnattempts.SpawnWalk;

import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.structure.Structure;

import net.fabricmc.loader.api.FabricLoader;

/**
 * Some structures have mobs of their own, like a fortress. For every attempt to spawn a mob the game goes through all
 * structures that may reach into the chunk, and hardly any of them has. Here a chunk remembers those that do.
 */
public final class StructureMobs {
	private static final String FEATURE = "structure-mobs";
	public static final @Nullable Verify VERIFY = Features.isVerified(FEATURE) ? Verify.of(FEATURE) : null;
	/** Rules of Carpet give mobs to more structures. The keys are pairs of a category and the name of a structure. */
	private static final @Nullable Map<?, ?> CARPET = findCarpet();
	/** Only used in verify mode, on the server thread. */
	private static boolean asksAll;

	/** A chunk that remembers its structures with mobs. */
	public interface Keeping {
		Map<Structure, LongSet> weft$structuresWithMobs(MobCategory category, ServerLevel level);
	}

	private StructureMobs() { }

	/** Returns null if all structures have to be asked. */
	public static @Nullable Map<Structure, LongSet> find(ServerLevel level, BlockPos pos, MobCategory category) {
		if (CARPET == null || asksAll) return null;

		int x = SectionPos.blockToSectionCoord(pos.getX()), z = SectionPos.blockToSectionCoord(pos.getZ());
		LevelChunk chunk = level instanceof SpawnWalk.Keeping walking ? walking.weft$spawnWalk().chunk(x, z) : level.getChunkSource().getChunkNow(x, z);
		return chunk instanceof Keeping keeping ? keeping.weft$structuresWithMobs(category, level) : null;
	}

	/** Whether a structure that reaches into the chunk may have mobs of its own. */
	public static boolean mayHaveMobs(LevelChunk chunk, MobCategory category, ServerLevel level) {
		return CARPET != null && chunk instanceof Keeping keeping ? !keeping.weft$structuresWithMobs(category, level).isEmpty() : chunk.hasAnyStructureReferences();
	}

	/** In the same order, because the first structure at a place decides. */
	public static Map<Structure, LongSet> choose(Map<Structure, LongSet> all, MobCategory category, ServerLevel level) {
		Map<Structure, LongSet> chosen = new LinkedHashMap<>();

		all.forEach((structure, starts) -> {
			if (structure.spawnOverrides().containsKey(category) || isKnownToCarpet(structure, level)) chosen.put(structure, starts);
		});

		return chosen.isEmpty() ? Map.of() : chosen;
	}

	private static boolean isKnownToCarpet(Structure structure, ServerLevel level) {
		Object name = level.registryAccess().lookupOrThrow(Registries.STRUCTURE).getResourceKey(structure).orElse(null);
		return name == null || CARPET.keySet().stream().anyMatch(key -> !(key instanceof Map.Entry<?, ?> pair) || name.equals(pair.getValue()));
	}

	/** Returns null if Carpet is there without the table that we know. */
	private static @Nullable Map<?, ?> findCarpet() {
		if (!FabricLoader.getInstance().isModLoaded("carpet")) return Map.of();

		try {
			Field table = Class.forName("carpet.utils.SpawnOverrides").getDeclaredField("carpetOverrides");
			table.setAccessible(true);
			return (Map<?, ?>) table.get(null);
		} catch (ReflectiveOperationException | ClassCastException e) {
			LogUtils.getLogger().warn("[weft-fabric] {} does nothing, because this version of Carpet is not known", FEATURE, e);
			return null;
		}
	}

	public static void askAll(boolean all) {
		asksAll = all;
	}
}
