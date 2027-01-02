/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.areas;

import java.util.function.Supplier;

import org.jetbrains.annotations.Nullable;

import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ChunkLevel;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;

/**
 * What an area thread gets where the game answers only the server thread. To all others it says null, or lets them wait until
 * the server thread has time, and while areas run that is never.
 *
 * <p>A chunk that is there needs nobody: which chunks there are, and which of them are complete, changes only at rest. If the
 * server thread would have to wait for a chunk, the turn makes a late call, and if the chunk belongs to another area, all others
 * stand from then on until the turn is over. Either way the answer is the one that the server thread would get.
 */
public final class Access {
	/** What the chunks of a level are asked. Only the first two may be used in the middle of a round. */
	public interface Chunks {
		ServerLevel weft$level();

		/** Null if nobody wants to have the chunk. */
		@Nullable ChunkHolder weft$holder(long chunk);

		/**
		 * True once per tick for every chunk: then a question leaves a ticket behind, so that the chunk stays for another tick. May
		 * be asked in a round if the chunk is on the own land.
		 */
		boolean weft$isAskedFirst(ChunkHolder holder);

		void weft$giveTicket(int x, int z, int level);

		/** {@code ServerChunkCache.getChunk}. */
		@Nullable ChunkAccess weft$ask(int x, int z, ChunkStatus status, boolean create);
	}

	/** A chunk, whether it is there or only wanted. */
	public interface Holder {
		/** Remembers the number of the tick, and returns whether it was another one before. */
		boolean weft$isAskedFirst(long tick);
	}

	private Access() { }

	/** Whether the calling thread runs the turns of an area beside other ones. */
	public static boolean isArea() {
		return Thread.currentThread() instanceof AreaThread;
	}

	/** Who asks for a block entity. An area thread gets the same answer as the server thread. */
	public static Thread asking(Level level) {
		Thread thread = Thread.currentThread();
		return thread instanceof AreaThread ? Here.server() : thread;
	}

	/** {@code ServerChunkCache.getChunk}. */
	public static @Nullable ChunkAccess chunk(Chunks chunks, int x, int z, ChunkStatus status, boolean create) {
		Here here = AreaThread.current().here;
		ServerLevel level = chunks.weft$level();
		ChunkAccess recent = level == here.level() ? here.recentChunks.get(x, z, status) : null;
		if (recent != null) return recent;

		int ticketLevel = ChunkLevel.byStatus(status);
		ChunkHolder holder = chunks.weft$holder(ChunkPos.asLong(x, z));
		boolean isWanted = holder != null && holder.getTicketLevel() <= ticketLevel;
		if (!isWanted && !create) return null;

		ChunkAccess chunk = isWanted ? holder.getChunkIfPresent(status) : null;
		boolean isOwn = !here.isOutside(level, x, z);
		boolean mayRead = isOwn || isFinal(status) || here.staysAlone() || !here.isForeign(level, x, z);
		if (chunk == null || !mayRead) return leave(here, mayRead ? Crossing.MISSING_CHUNK : Crossing.FOREIGN_CHUNK, level, x, z, () -> chunks.weft$ask(x, z, status, create));

		if (isOwn) {
			if (create && chunks.weft$isAskedFirst(holder)) here.notes.add(() -> chunks.weft$giveTicket(x, z, ticketLevel));
			here.recentChunks.add(x, z, status, chunk);
		} else if (create) {
			// two areas may ask for it at the same time
			here.notes.add(() -> {
				if (chunks.weft$isAskedFirst(holder)) chunks.weft$giveTicket(x, z, ticketLevel);
			});
		}

		return chunk;
	}

	/**
	 * Who asks for one of these stages wants to know where structures are, or the biome. In a chunk that has come that far no turn
	 * changes it any more, so it can be read from everywhere. Mobs that spawn ask for structures up to 8 chunks away, and a zombie
	 * villager that is being made asks for the biome at 0, 0, 0, because it has no other place yet.
	 */
	private static boolean isFinal(ChunkStatus status) {
		return status == ChunkStatus.STRUCTURE_STARTS || status == ChunkStatus.STRUCTURE_REFERENCES || status == ChunkStatus.BIOMES;
	}

	/** {@code ServerChunkCache.getChunkNow}, which never waits and leaves no ticket. */
	public static @Nullable LevelChunk chunkNow(Chunks chunks, int x, int z) {
		return chunkNow(chunks, x, z, false);
	}

	/**
	 * The same for our shortcuts that take the complete chunk instead of one of the stages in {@link #isFinal}. They only want to
	 * know what no turn changes, so it may be on the land of another area. Also for the server thread.
	 */
	public static @Nullable LevelChunk chunkWithFinals(ServerLevel level, int x, int z) {
		ServerChunkCache chunks = level.getChunkSource();
		return isArea() ? chunkNow((Chunks) chunks, x, z, true) : chunks.getChunkNow(x, z);
	}

	static @Nullable LevelChunk chunkNow(Chunks chunks, int x, int z, boolean wantsFinals) {
		Here here = AreaThread.current().here;
		ServerLevel level = chunks.weft$level();
		if (level == here.level() && here.recentChunks.get(x, z, ChunkStatus.FULL) instanceof LevelChunk recent) return recent;

		ChunkHolder holder = chunks.weft$holder(ChunkPos.asLong(x, z));
		if (holder == null || !(holder.getChunkIfPresent(ChunkStatus.FULL) instanceof LevelChunk chunk)) return null;

		return wantsFinals || here.staysAlone() || !here.isForeign(level, x, z) ? chunk : leave(here, Crossing.FOREIGN_CHUNK, level, x, z, () -> chunk);
	}

	/** {@code ServerChunkCache.getChunkFuture}, which waits too. No turn is known to use it. */
	public static <T> T chunkLater(Chunks chunks, int x, int z, Supplier<T> question) {
		Here here = AreaThread.current().here;
		ServerLevel level = chunks.weft$level();
		return leave(here, here.isForeign(level, x, z) ? Crossing.FOREIGN_CHUNK : Crossing.MISSING_CHUNK, level, x, z, question);
	}

	private static <T> T leave(Here here, Crossing crossing, ServerLevel level, int x, int z, Supplier<T> question) {
		return here.leave(crossing, level, x * 16 + 8, z * 16 + 8, question);
	}
}
