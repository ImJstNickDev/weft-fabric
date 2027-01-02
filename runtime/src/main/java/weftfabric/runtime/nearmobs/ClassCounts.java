/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.nearmobs;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicIntegerArray;

import it.unimi.dsi.fastutil.HashCommon;
import it.unimi.dsi.fastutil.objects.Reference2IntMap;
import it.unimi.dsi.fastutil.objects.Reference2IntOpenHashMap;
import weftfabric.runtime.areas.Notes;

import net.minecraft.core.SectionPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.entity.EntitySection;
import net.minecraft.world.phys.AABB;

/**
 * Counts the entities of a level in cells of 4 by 4 chunks, for each class that somebody has looked for. A cell also counts
 * what a search would not find, for example in chunks that are not active, so only "nobody" is an answer.
 *
 * <p>Areas on several threads count and search side by side. A cell with land belongs to one of them, so it sees at once what
 * it has changed there itself. A new class is only added while all of them stand.
 */
public final class ClassCounts {
	private static final int SHIFT = 2;
	/** With more cells than this the search itself is not slower. */
	private static final int MOST_CELLS = 16;

	/** Each class that is looked for has a number. It counts its subclasses too. */
	private final Reference2IntMap<Class<?>> numbers = new Reference2IntOpenHashMap<>();
	/** By the class of an entity: the numbers of all classes it is part of. Filled when needed. */
	private final Map<Class<?>, int[]> numbersOf = new ConcurrentHashMap<>();
	/** The cells with sections, by {@link #key}. */
	private final Map<Long, Cell> cells = new ConcurrentHashMap<>();

	public ClassCounts() {
		numbers.defaultReturnValue(-1);
	}

	/** An {@link EntitySection} of a level. */
	public interface Counted {
		/** From now on it says who comes and goes. */
		void weft$countIn(Cell cell);
	}

	/** All sections of a level. */
	public interface Searchable {
		boolean weft$hasNobodyIn(Class<?> type, AABB box);
	}

	/** The numbers of one place. Entities of two areas can only meet where nothing is loaded, and even there none gets lost. */
	public final class Cell {
		private final List<EntitySection<?>> sections = new ArrayList<>();
		/** By the number of the class. */
		private AtomicIntegerArray counts = new AtomicIntegerArray(Math.max(16, numbers.size()));

		public void added(Object entity) {
			for (int number : numbersOf(entity)) counts.incrementAndGet(number);
		}

		public void removed(Object entity) {
			for (int number : numbersOf(entity)) counts.decrementAndGet(number);
		}

		private void count(Class<?> type, int number) {
			if (number == counts.length()) {
				AtomicIntegerArray more = new AtomicIntegerArray(2 * number);
				for (int i = 0; i < number; i++) more.set(i, counts.get(i));
				counts = more;
			}

			for (EntitySection<?> section : sections) counts.addAndGet(number, (int) section.getEntities().filter(type::isInstance).count());
		}
	}

	private int[] numbersOf(Object entity) {
		int[] known = numbersOf.get(entity.getClass());
		if (known != null) return known;

		int[] ret = numbers.reference2IntEntrySet().stream().filter(entry -> entry.getKey().isInstance(entity)).mapToInt(Reference2IntMap.Entry::getIntValue).toArray();
		numbersOf.put(entity.getClass(), ret);
		return ret;
	}

	/** In a hash table the plain number of a place would share its slot with many others. */
	private static long key(int x, int z) {
		return HashCommon.mix(ChunkPos.asLong(x, z));
	}

	private static long key(long section) {
		return key(SectionPos.x(section) >> SHIFT, SectionPos.z(section) >> SHIFT);
	}

	/** A new section, still without entities. Returns the cell that it has to tell who comes and goes. */
	public Cell join(EntitySection<?> added, long section) {
		return cells.compute(key(section), (key, known) -> {
			Cell cell = known == null ? new Cell() : known;
			cell.sections.add(added);
			return cell;
		});
	}

	/** An empty section that nobody needs any more. */
	public void leave(EntitySection<?> removed, long section) {
		cells.computeIfPresent(key(section), (key, cell) -> {
			cell.sections.remove(removed);
			return cell.sections.isEmpty() ? null : cell;
		});
	}

	/** True only if a search finds nobody. */
	public boolean hasNobodyIn(Class<?> type, AABB box) {
		int number = numbers.getInt(type);

		if (number < 0) {
			Notes.make(() -> count(type));
			number = numbers.getInt(type);
			if (number < 0) return false; // in the middle of a round nobody can go through all entities
		}

		// the same border as in EntitySectionStorage.forEachAccessibleNonEmptySection
		int fromX = SectionPos.posToSectionCoord(box.minX - 2.0) >> SHIFT, toX = SectionPos.posToSectionCoord(box.maxX + 2.0) >> SHIFT;
		int fromZ = SectionPos.posToSectionCoord(box.minZ - 2.0) >> SHIFT, toZ = SectionPos.posToSectionCoord(box.maxZ + 2.0) >> SHIFT;
		if ((toX - fromX + 1L) * (toZ - fromZ + 1L) > MOST_CELLS) return false;

		for (int x = fromX; x <= toX; x++) {
			for (int z = fromZ; z <= toZ; z++) {
				Cell cell = cells.get(key(x, z));
				if (cell != null && cell.counts.get(number) != 0) return false;
			}
		}

		return true;
	}

	private void count(Class<?> type) {
		int number = numbers.size();
		if (numbers.putIfAbsent(type, number) >= 0) return; // another area has looked for it too

		for (Cell cell : cells.values()) cell.count(type, number);
		numbersOf.clear();
	}
}
