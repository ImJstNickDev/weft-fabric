/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.structures;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import it.unimi.dsi.fastutil.longs.LongIterator;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import org.jetbrains.annotations.Nullable;
import weftfabric.launch.Features;
import weftfabric.runtime.Verify;
import weftfabric.runtime.templates.StructureTemplates;

import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.chunk.storage.SerializableChunkData;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;

/**
 * Where the structures of a level begin. A chunk only knows in which other chunk, up to 8 away, a structure begins, and
 * that chunk knows the pieces. If it is not there, the game loads it while the server waits: for every attempt to spawn a
 * mob and for every advancement that asks for the structure.
 *
 * <p>A start does not change once its chunk is made, so here it is kept. Chunks that come from the disk have their starts
 * read ahead, beside the server thread. A chunk that is there is asked as always. The idea comes from Weft.
 */
public final class StructureStarts {
	private static final String FEATURE = "structure-starts";
	private static final @Nullable Verify VERIFY = Features.isVerified(FEATURE) ? Verify.of(FEATURE) : null;
	/** A structure has many pieces, but there are only a few around every player. */
	private static final int MOST_STARTS = 4096;
	private static final int MOST_READ_AHEAD = 256;
	private static final int MOST_READS = 16;

	/** A level that keeps its starts. */
	public interface Keeping {
		StructureStarts weft$structureStarts();
	}

	/** What is asked of the chunks of a level. */
	public interface Chunks {
		boolean weft$isThere(long chunk, ChunkStatus status);
	}

	private record Key(Structure structure, long chunk) { }

	private static final class Limited<K, V> extends LinkedHashMap<K, V> {
		private final int most;

		private Limited(int most) {
			super(16, 0.75F, true);
			this.most = most;
		}

		@Override
		protected boolean removeEldestEntry(Map.Entry<K, V> eldest) {
			return size() > most;
		}
	}

	private final ServerLevel level;
	/** An invalid start stands for none. */
	private final Map<Key, StructureStart> starts = new Limited<>(MOST_STARTS);
	/** What the disk says about all starts of a chunk. It becomes a start when somebody asks, on the server thread like in the game. */
	private final Map<Long, CompoundTag> readAhead = new Limited<>(MOST_READ_AHEAD);
	private final LongOpenHashSet reading = new LongOpenHashSet();
	private final Set<Structure> asked = new HashSet<>();

	public StructureStarts(ServerLevel level) {
		this.level = level;
	}

	/** Returns null if the chunk has to be asked. */
	public @Nullable StructureStart find(Structure structure, long chunk) {
		if (!level.getServer().isSameThread() || isThere(chunk)) return null;

		Key key = new Key(structure, chunk);
		CompoundTag saved;

		synchronized (this) {
			asked.add(structure);
			StructureStart start = starts.get(key);
			if (start != null) return start;

			saved = readAhead.get(chunk);
		}

		if (saved == null) return null;

		StructureStart start = load(structure, saved);
		keep(structure, chunk, start);
		return start == null ? StructureStart.INVALID_START : start;
	}

	private @Nullable StructureStart load(Structure structure, CompoundTag saved) {
		ResourceLocation name = level.registryAccess().lookupOrThrow(Registries.STRUCTURE).getKey(structure);
		Optional<CompoundTag> start = name == null ? Optional.empty() : saved.getCompound(name.toString());
		return start.map(tag -> StructureStart.loadStaticStart(StructurePieceSerializationContext.fromLevel(level), tag, level.getSeed())).orElse(null);
	}

	/** Called with the answer of a chunk. */
	public synchronized void keep(Structure structure, long chunk, @Nullable StructureStart start) {
		if (level.getServer().isSameThread()) starts.put(new Key(structure, chunk), start == null ? StructureStart.INVALID_START : start);
	}

	/** Called when somebody gives a chunk another start. */
	public synchronized void forget(long chunk) {
		starts.keySet().removeIf(key -> key.chunk == chunk);
		readAhead.remove(chunk);
		reading.remove(chunk);
	}

	private boolean isThere(long chunk) {
		return ((Chunks) level.getChunkSource()).weft$isThere(chunk, ChunkStatus.STRUCTURE_STARTS);
	}

	/** Called on the server thread when a chunk is complete. */
	public void readAhead(LevelChunk chunk, ChunkReader reader) {
		for (Map.Entry<Structure, LongSet> entry : chunk.getAllReferences().entrySet()) {
			for (LongIterator chunks = entry.getValue().iterator(); chunks.hasNext(); ) {
				long start = chunks.nextLong();
				if (!isWorthReading(entry.getKey(), start) || isThere(start)) continue;

				reader.read(start).whenComplete((saved, error) -> finish(start, saved == null ? null : saved.orElse(null)));
			}
		}
	}

	private synchronized boolean isWorthReading(Structure structure, long chunk) {
		if (structure.spawnOverrides().isEmpty() && !asked.contains(structure)) return false;
		if (reading.size() >= MOST_READS || readAhead.containsKey(chunk) || starts.containsKey(new Key(structure, chunk))) return false;
		return reading.add(chunk);
	}

	/** Called on any thread. Only complete chunks count, others may still get their starts. */
	private void finish(long chunk, @Nullable CompoundTag saved) {
		boolean isComplete = saved != null && SerializableChunkData.getChunkStatusFromTag(saved) == ChunkStatus.FULL;
		CompoundTag begun = isComplete ? saved.getCompoundOrEmpty("structures").getCompoundOrEmpty("starts") : null;
		if (begun != null) StructureTemplates.readAhead(level, begun);

		synchronized (this) {
			if (reading.remove(chunk) && begun != null) readAhead.put(chunk, begun);
		}
	}

	/** In verify mode the chunk is asked all the same. */
	public static boolean asksAlways() {
		return VERIFY != null;
	}

	/** Returns what the game gets. */
	public static @Nullable StructureStart compare(StructureStart ours, @Nullable StructureStart start, Structure structure) {
		if (VERIFY != null) {
			VERIFY.countComparison();
			if (!isSame(ours, start)) VERIFY.report(() -> structure + ": " + ours.getPieces() + " instead of " + (start == null ? null : start.getPieces()));
		}

		return start;
	}

	/** Only called in verify mode. */
	public static void compareReferences(ChunkAccess ours, ChunkAccess chunk) {
		VERIFY.compare(true, ours.getAllReferences().equals(chunk.getAllReferences()), () -> "structures at " + chunk.getPos() + ": " + ours.getAllReferences() + " instead of " + chunk.getAllReferences());
	}

	private static boolean isSame(StructureStart ours, @Nullable StructureStart start) {
		if (start == null || !start.isValid()) return !ours.isValid();

		return ours.isValid() && ours.getChunkPos().equals(start.getChunkPos()) && ours.getBoundingBox().equals(start.getBoundingBox()) && boxes(ours).equals(boxes(start));
	}

	private static List<BoundingBox> boxes(StructureStart start) {
		return start.getPieces().stream().map(StructurePiece::getBoundingBox).toList();
	}
}
