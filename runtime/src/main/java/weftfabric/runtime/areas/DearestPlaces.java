/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.areas;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;

/** Which areas take the most time at the moment, and who is there. For a command and not for a file, because it names places. */
final class DearestPlaces {
	private static final int MOST_AREAS = 10, MOST_KINDS = 5;

	private static final class Place {
		private final Area area;
		private int minX = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE;
		private int chunks, players, entities;
		private final Map<EntityType<?>, Integer> kinds = new HashMap<>();

		private Place(Area area) {
			this.area = area;
		}

		private void add(Cell cell) {
			minX = Math.min(minX, cell.x);
			minZ = Math.min(minZ, cell.z);
			maxX = Math.max(maxX, cell.x + 1);
			maxZ = Math.max(maxZ, cell.z + 1);
			chunks += cell.chunkCount();
		}

		private void add(Entity entity) {
			if (entity instanceof ServerPlayer) {
				players++;
			} else {
				entities++;
				kinds.merge(entity.getType(), 1, Integer::sum);
			}
		}

		private static int middle(int min, int max) {
			return (min + max) * (16 << Cell.SHIFT) / 2;
		}

		private String describe() {
			StringBuilder most = new StringBuilder();
			kinds.entrySet().stream().sorted(Map.Entry.<EntityType<?>, Integer>comparingByValue().reversed()).limit(MOST_KINDS)
					.forEach(kind -> most.append(most.isEmpty() ? "" : ", ").append(kind.getValue()).append(' ').append(EntityType.getKey(kind.getKey()).getPath()));
			return String.format(Locale.ROOT, "  %6.2f %6.2f   x %d, z %d   %d chunks, %d players, %d entities: %s", area.entityNanos / 1e6, area.chunkNanos / 1e6,
					middle(minX, maxX), middle(minZ, maxZ), chunks, players, entities, most);
		}
	}

	private DearestPlaces() { }

	/** Nothing if the loops of this level are not shared, because then nobody measures its areas. */
	static List<String> describe(ServerLevel level, Land land) {
		if (!land.isDivided()) return List.of();

		Map<Area, Place> places = new HashMap<>();

		for (Cell cell : land.cells()) {
			if (cell.area != null) places.computeIfAbsent(cell.area, Place::new).add(cell);
		}

		for (Entity entity : level.getAllEntities()) {
			Cell cell = land.cellOf(entity);
			if (cell != null && cell.area != null) places.get(cell.area).add(entity);
		}

		List<String> lines = new ArrayList<>();
		lines.add(level.dimension().location() + ", ms in a tick for entities and for chunks, the middle of the area, what is there:");
		places.values().stream().sorted(Comparator.comparingLong((Place place) -> place.area.entityNanos + place.area.chunkNanos).reversed())
				.limit(MOST_AREAS).forEach(place -> lines.add(place.describe()));
		return lines;
	}
}
