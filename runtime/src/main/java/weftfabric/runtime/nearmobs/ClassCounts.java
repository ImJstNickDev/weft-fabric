/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.nearmobs;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.objects.Reference2ObjectOpenHashMap;

import net.minecraft.core.SectionPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.entity.EntitySection;
import net.minecraft.world.phys.AABB;

/**
 * Counts the entities of a level in areas of 4 by 4 chunks, for each class that somebody has looked for. An area also counts
 * what a search would not find, for example in chunks that are not active, so only "nobody" is an answer.
 */
public final class ClassCounts {
	private static final int SHIFT = 2;
	/** With more areas than this the search itself is not slower. */
	private static final int MOST_AREAS = 16;

	/** By the class that is looked for. It counts its subclasses too. An area with nobody has no entry. */
	private final Map<Class<?>, Long2IntOpenHashMap> wanted = new Reference2ObjectOpenHashMap<>();
	/** By the class of an entity: all counts it is part of. Filled when needed. */
	private final Map<Class<?>, List<Long2IntOpenHashMap>> byClass = new Reference2ObjectOpenHashMap<>();

	/** An {@link EntitySection} of a level. */
	public interface Counted {
		void weft$countIn(ClassCounts counts, long section);
	}

	/** All sections of a level. */
	public interface Searchable {
		boolean weft$hasNobodyIn(Class<?> type, AABB box);
	}

	public void added(Object entity, long section) {
		long area = area(section);

		for (Long2IntOpenHashMap counts : countsOf(entity)) {
			counts.addTo(area, 1);
		}
	}

	public void removed(Object entity, long section) {
		long area = area(section);

		for (Long2IntOpenHashMap counts : countsOf(entity)) {
			if (counts.addTo(area, -1) == 1) counts.remove(area);
		}
	}

	private List<Long2IntOpenHashMap> countsOf(Object entity) {
		List<Long2IntOpenHashMap> ret = byClass.get(entity.getClass());

		if (ret == null) {
			ret = new ArrayList<>();

			for (Map.Entry<Class<?>, Long2IntOpenHashMap> entry : wanted.entrySet()) {
				if (entry.getKey().isInstance(entity)) ret.add(entry.getValue());
			}

			byClass.put(entity.getClass(), ret);
		}

		return ret;
	}

	private static long area(long section) {
		return ChunkPos.asLong(SectionPos.x(section) >> SHIFT, SectionPos.z(section) >> SHIFT);
	}

	/**
	 * True only if a search finds nobody.
	 *
	 * @param sections all there are. They are counted when somebody looks for a class for the first time
	 */
	public boolean hasNobodyIn(Class<?> type, AABB box, Long2ObjectMap<? extends EntitySection<?>> sections) {
		Long2IntOpenHashMap counts = wanted.get(type);
		if (counts == null) counts = count(type, sections);
		if (counts.isEmpty()) return true;

		// the same border as in EntitySectionStorage.forEachAccessibleNonEmptySection
		int fromX = SectionPos.posToSectionCoord(box.minX - 2.0) >> SHIFT, toX = SectionPos.posToSectionCoord(box.maxX + 2.0) >> SHIFT;
		int fromZ = SectionPos.posToSectionCoord(box.minZ - 2.0) >> SHIFT, toZ = SectionPos.posToSectionCoord(box.maxZ + 2.0) >> SHIFT;
		if ((toX - fromX + 1L) * (toZ - fromZ + 1L) > MOST_AREAS) return false;

		for (int x = fromX; x <= toX; x++) {
			for (int z = fromZ; z <= toZ; z++) {
				if (counts.containsKey(ChunkPos.asLong(x, z))) return false;
			}
		}

		return true;
	}

	private Long2IntOpenHashMap count(Class<?> type, Long2ObjectMap<? extends EntitySection<?>> sections) {
		Long2IntOpenHashMap counts = new Long2IntOpenHashMap();
		sections.forEach((section, entities) -> entities.getEntities().filter(type::isInstance).forEach(entity -> counts.addTo(area(section), 1)));
		wanted.put(type, counts);
		byClass.clear();

		return counts;
	}
}
