/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.chunklist;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.LongFunction;

import it.unimi.dsi.fastutil.objects.Reference2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.ReferenceOpenHashSet;
import org.jetbrains.annotations.Nullable;
import weftfabric.launch.Features;
import weftfabric.runtime.Verify;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;

/** The lists of chunks that a level goes through in every tick: those where mobs may spawn, and those that get random ticks. */
public final class ChunkLists {
	private static final String FEATURE = "chunk-list", LOADER_FEATURE = "loader-chunks";
	public static final @Nullable Verify VERIFY = Features.isVerified(FEATURE) ? Verify.of(FEATURE) : null;
	/**
	 * Chunk Loaders adds its chunks right after the game has made the list, and only those that are not in there yet. To know
	 * that, it makes a set of the whole list. So it finds an empty list and adds all, and we leave out what we have.
	 */
	private static final boolean FILLED_LATER = VERIFY == null && Features.state(LOADER_FEATURE) == Features.State.ON;
	private static final int CHECKED_PER_TICK = 4;

	private final ChunkTable<LevelChunk> spawning = new ChunkTable<>();
	private final ChunkTable<LevelChunk> ticking = new ChunkTable<>();
	/** By identity: after a death the new player has the number of the old one. */
	private final Map<ServerPlayer, Circle> circles = new Reference2ObjectOpenHashMap<>();
	private final InhabitedClock clock = new InhabitedClock();
	private List<LevelChunk> own = List.of();
	/** Chunks that another mod has put into the list of this tick. */
	private final List<LevelChunk> added = new ArrayList<>();
	private int checked;

	/** Implemented by the distance manager, which knows the places of both lists. */
	public interface Owner {
		ChunkLists weft$chunkLists();
	}

	/** Implemented by the part of it that knows where entities tick. */
	public interface TickingPlaces {
		void weft$reportTo(ChunkTable<LevelChunk> table);
	}

	/** Null if the feature is off. */
	public static @Nullable ChunkLists of(ServerLevel level) {
		return level.getChunkSource().chunkMap.getDistanceManager() instanceof Owner owner ? owner.weft$chunkLists() : null;
	}

	public ChunkTable<LevelChunk> ticking() {
		return ticking;
	}

	public InhabitedClock clock() {
		return clock;
	}

	/** A player came so close to this chunk that the game has to look at it. */
	public void addCandidate(long pos) {
		if (spawning.contains(pos)) return;
		int near = 0;

		for (Circle circle : circles.values()) {
			if (circle.contains(ChunkPos.getX(pos), ChunkPos.getZ(pos))) near++;
		}

		spawning.set(pos, near);
	}

	public void removeCandidate(long pos) {
		spawning.remove(pos);
	}

	/** The chunk changed its state. */
	public void forget(long pos) {
		spawning.forget(pos);
		ticking.forget(pos);
	}

	/** Called when the candidates are up to date. */
	public void collect(Set<ServerPlayer> players, LongFunction<@Nullable LevelChunk> find, List<LevelChunk> into) {
		if (clock.isRunning()) finishTurns(); // the last tick broke off
		followPlayers(players);
		own = spawning.update(find, chunk -> ((Inhabited) chunk).weft$start(clock), chunk -> ((Inhabited) chunk).weft$stop());
		if (!FILLED_LATER && VERIFY == null) into.addAll(own);
	}

	/** Looked at once per tick, so it does not matter who moves a player and how. */
	private void followPlayers(Set<ServerPlayer> players) {
		for (ServerPlayer player : players) {
			Circle before = circles.getOrDefault(player, Circle.NONE);
			Circle now = before;

			if (player.isSpectator()) {
				now = Circle.NONE;
			} else if (!before.isAt(player.getX(), player.getZ())) {
				now = new Circle(player.getX(), player.getZ());
			}

			if (now != before) before.changeTo(now, this::changeNear);
			circles.put(player, now);
		}

		if (circles.size() == players.size()) return;
		Set<ServerPlayer> present = new ReferenceOpenHashSet<>(players);
		circles.entrySet().removeIf(entry -> {
			if (present.contains(entry.getKey())) return false;
			entry.getValue().changeTo(Circle.NONE, this::changeNear);
			return true;
		});
	}

	private void changeNear(int x, int z, int change) {
		spawning.add(ChunkPos.asLong(x, z), change);
	}

	/** In verify mode, with the list of the game. */
	public void compareSpawning(List<LevelChunk> original) {
		VERIFY.compare(true, original.equals(own), () -> describe("for spawning", original, own));
	}

	/** Called when other mods have added their chunks, and before the list is shuffled. */
	public void beginTurns(List<LevelChunk> list, long ticks) {
		if (FILLED_LATER) {
			List<LevelChunk> others = List.copyOf(list);
			list.clear();
			list.addAll(own);

			for (LevelChunk chunk : others) {
				if (!((Inhabited) chunk).weft$isCounted()) list.add(chunk);
			}
		}

		for (int i = own.size(); i < list.size(); i++) {
			LevelChunk chunk = list.get(i);
			if (((Inhabited) chunk).weft$isCounted()) continue;
			((Inhabited) chunk).weft$start(clock);
			added.add(chunk);
		}

		clock.begin(list, ticks);
	}

	/** Areas will have the turns of the list side by side, until {@link #finishTurns}. */
	public void shareTurns() {
		clock.share();
	}

	/** The game has gone through the list, but if areas share the turns, they only come now. */
	public void endTurns() {
		if (clock.isRunning() && !clock.isShared()) finishTurns();
	}

	public void finishTurns() {
		clock.end();
		added.forEach(chunk -> ((Inhabited) chunk).weft$stop());
		added.clear();
		if (VERIFY == null || own.isEmpty()) return;

		for (int i = 0; i < CHECKED_PER_TICK; i++) {
			checked = (checked + 1) % own.size();
			own.get(checked).getInhabitedTime(); // compares
		}
	}

	public void forEachTicking(LongFunction<@Nullable LevelChunk> find, Consumer<LevelChunk> action) {
		List<LevelChunk> chunks = ticking.update(find, chunk -> { }, chunk -> { });

		for (int i = 0; i < chunks.size(); i++) {
			LevelChunk chunk = chunks.get(i);
			// a tick can load chunks, and then others may lose their state
			if (isStillTicking(chunk)) action.accept(chunk);
		}
	}

	/** Whether a chunk of the list for random ticks still belongs there. */
	public boolean isStillTicking(LevelChunk chunk) {
		return !ticking.isStale() || ticking.isReady(chunk.getPos().toLong(), chunk);
	}

	/** Runs the original and compares its chunks. */
	public void verifyTicking(LongFunction<@Nullable LevelChunk> find, Consumer<LevelChunk> action, Consumer<Consumer<LevelChunk>> original) {
		List<LevelChunk> ours = ticking.update(find, chunk -> { }, chunk -> { });
		List<LevelChunk> expected = new ArrayList<>();
		original.accept(chunk -> {
			expected.add(chunk);
			action.accept(chunk);
		});
		if (!ticking.isStale()) VERIFY.compare(true, expected.equals(ours), () -> describe("for random ticks", expected, ours));
	}

	private static String describe(String what, List<LevelChunk> original, List<LevelChunk> ours) {
		int same = 0;
		while (same < original.size() && same < ours.size() && original.get(same) == ours.get(same)) same++;
		return original.size() + " chunks " + what + ", here " + ours.size() + ", the first " + same + " are equal, then the game has "
				+ (same < original.size() ? original.get(same).getPos() : "none") + " and we have " + (same < ours.size() ? ours.get(same).getPos() : "none");
	}
}
