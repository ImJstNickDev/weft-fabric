/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.watched;

import java.util.Objects;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import it.unimi.dsi.fastutil.objects.ObjectCollection;
import it.unimi.dsi.fastutil.objects.ObjectLists;
import it.unimi.dsi.fastutil.objects.Reference2IntOpenHashMap;
import it.unimi.dsi.fastutil.objects.ReferenceArrayList;
import it.unimi.dsi.fastutil.objects.ReferenceOpenHashSet;
import org.jetbrains.annotations.Nullable;

import net.minecraft.world.level.ChunkPos;

/**
 * Knows in which chunk each entity is that players can see, and how many of them each player sees. So the few that
 * appear or disappear when a player moves are found without asking all of them. One per level, only for the server thread.
 */
public final class WatchedEntities {
	private final Long2ObjectOpenHashMap<ReferenceArrayList<Watched>> chunks = new Long2ObjectOpenHashMap<>();
	private final Reference2IntOpenHashMap<Object> seen = new Reference2IntOpenHashMap<>();
	/** Only in verify mode: what should change, and what the game has changed since then. */
	private @Nullable ReferenceOpenHashSet<Watched> expected;
	private @Nullable ReferenceOpenHashSet<Watched> changed;

	public void add(Watched watched, long chunk) {
		watched.weft$setChunk(chunk);
		chunks.computeIfAbsent(chunk, key -> new ReferenceArrayList<>(4)).add(watched);
	}

	public void move(Watched watched, long chunk) {
		if (watched.weft$chunk() == chunk) return;
		takeOut(watched);
		add(watched, chunk);
	}

	/** Called when players can no longer see the entity at all. */
	public void remove(Watched watched) {
		takeOut(watched);
		for (Object player : watched.weft$seenBy()) seen.addTo(player, -1);
	}

	private void takeOut(Watched watched) {
		ReferenceArrayList<Watched> neighbours = chunks.get(watched.weft$chunk());
		Watched last = neighbours.pop();
		int place = last == watched ? -1 : neighbours.indexOf(watched);
		if (place >= 0) neighbours.set(place, last);
		if (neighbours.isEmpty()) chunks.remove(watched.weft$chunk());
	}

	/** Called for each player who begins or ends to see an entity. */
	public void noteChange(Watched watched, Object player, boolean isSeen) {
		seen.addTo(player, isSeen ? 1 : -1);
		if (changed != null) changed.add(watched);
	}

	public void forget(Object player) {
		seen.removeInt(player);
	}

	/** Returns the entities of {@code all} that appear or disappear for the player. */
	public ReferenceOpenHashSet<Watched> findChanges(Viewer player, ObjectCollection<?> all) {
		ReferenceOpenHashSet<Watched> found = new ReferenceOpenHashSet<>(4);
		int distance = player.distance() + 1; // one more, for those that have just gone too far away
		int farAway = seen.getInt(player.key());

		for (int x = player.chunkX() - distance; x <= player.chunkX() + distance; x++) {
			for (int z = player.chunkZ() - distance; z <= player.chunkZ() + distance; z++) {
				ReferenceArrayList<Watched> here = chunks.get(ChunkPos.asLong(x, z));
				if (here == null) continue;
				boolean hasChunk = player.hasChunk(x, z);

				for (int i = 0; i < here.size(); i++) {
					Watched watched = here.get(i);
					boolean isSeen = player.sees(watched);
					if (isSeen) farAway--;
					if (isSeen != (hasChunk && player.shouldSee(watched))) found.add(watched);
				}
			}
		}

		if (farAway != 0) addFarAway(player, distance, all, found);
		return found;
	}

	/** After a teleport a player still sees what was around it before. */
	private void addFarAway(Viewer player, int distance, ObjectCollection<?> all, ReferenceOpenHashSet<Watched> found) {
		int count = 0;

		for (Object object : all) {
			Watched watched = (Watched) object;
			if (!player.sees(watched)) continue;
			count++;
			int x = ChunkPos.getX(watched.weft$chunk()) - player.chunkX();
			int z = ChunkPos.getZ(watched.weft$chunk()) - player.chunkZ();
			if (Math.max(Math.abs(x), Math.abs(z)) > distance) found.add(watched);
		}

		seen.put(player.key(), count);
	}

	/** Returns what was found in the order of the game. */
	static ObjectCollection<?> inOrder(ReferenceOpenHashSet<Watched> found, ObjectCollection<?> all) {
		if (found.isEmpty()) return ObjectLists.emptyList();
		if (found.size() == 1) return ObjectLists.singleton(found.iterator().next());
		ObjectArrayList<Object> ret = new ObjectArrayList<>(found.size());

		for (Object watched : all) {
			if (found.contains(watched)) ret.add(watched);
			if (ret.size() == found.size()) break;
		}

		return ret;
	}

	void startNoting(ReferenceOpenHashSet<Watched> found) {
		expected = found;
		changed = new ReferenceOpenHashSet<>();
	}

	boolean isAsExpected() {
		return Objects.equals(expected, changed);
	}

	String describe() {
		return "expected a change of " + names(expected) + ", but the game changed " + names(changed);
	}

	private static String names(@Nullable ReferenceOpenHashSet<Watched> all) {
		return all == null ? "nothing" : all.stream().map(watched -> watched.weft$entity().toString()).toList().toString();
	}
}
