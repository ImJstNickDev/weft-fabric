/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.watched;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.ObjectCollection;
import it.unimi.dsi.fastutil.objects.Reference2IntOpenHashMap;
import it.unimi.dsi.fastutil.objects.ReferenceArrayList;
import it.unimi.dsi.fastutil.objects.ReferenceLinkedOpenHashSet;
import it.unimi.dsi.fastutil.objects.ReferenceOpenHashSet;
import org.jetbrains.annotations.Nullable;
import weftfabric.runtime.areas.Notes;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;

/**
 * Knows in which chunk each entity is that players can see, and how many of them each player sees. So the few that
 * appear or disappear when a player moves are found without asking all of them. One per level. Only the server thread changes
 * it: what an area tells it in the middle of a round waits until all areas stand, in the order in which it happened.
 */
public final class WatchedEntities {
	private static final ServerPlayer[] NOBODY = {};

	private final Long2ObjectOpenHashMap<ReferenceArrayList<Watched>> chunks = new Long2ObjectOpenHashMap<>();
	private final Reference2IntOpenHashMap<Object> seen = new Reference2IntOpenHashMap<>();
	private final ReferenceLinkedOpenHashSet<ServerPlayer> moved = new ReferenceLinkedOpenHashSet<>();
	/** Only in verify mode: what should change, and what the game has changed since then. */
	private @Nullable ReferenceOpenHashSet<Watched> expected;
	private @Nullable ReferenceOpenHashSet<Watched> changed;

	public void add(Watched watched, long chunk) {
		Notes.make(() -> putInto(watched, chunk));
	}

	private void putInto(Watched watched, long chunk) {
		watched.weft$setChunk(chunk);
		chunks.computeIfAbsent(chunk, key -> new ReferenceArrayList<>(4)).add(watched);
	}

	public void move(Watched watched, long chunk) {
		Notes.make(() -> {
			if (watched.weft$chunk() == chunk) return;
			takeOut(watched);
			putInto(watched, chunk);
		});
	}

	/** Called when players can no longer see the entity at all. */
	public void remove(Watched watched) {
		Notes.make(() -> {
			takeOut(watched);
			for (Object player : watched.weft$seenBy()) seen.addTo(player, -1);
		});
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
		Notes.make(() -> {
			seen.addTo(player, isSeen ? 1 : -1);
			if (changed != null) changed.add(watched);
		});
	}

	public void forget(ServerPlayer player) {
		Notes.make(() -> {
			seen.removeInt(player.connection);
			moved.remove(player);
		});
	}

	/** Called for each step of a player. However many there are, it looks around once, at the start of the next tick. */
	void noteStep(ServerPlayer player) {
		moved.add(player);
	}

	/** Returns everybody who has moved since the last call. */
	ServerPlayer[] takeMoved() {
		ServerPlayer[] ret = moved.toArray(NOBODY);
		moved.clear();
		return ret;
	}

	/** Returns the entities of {@code all} that appear or disappear for the player. */
	List<Watched> findChanges(Viewer player, ObjectCollection<?> all) {
		List<Watched> found = new ArrayList<>();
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
	private void addFarAway(Viewer player, int distance, ObjectCollection<?> all, List<Watched> found) {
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

	void startNoting(List<Watched> found) {
		expected = new ReferenceOpenHashSet<>(found);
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
