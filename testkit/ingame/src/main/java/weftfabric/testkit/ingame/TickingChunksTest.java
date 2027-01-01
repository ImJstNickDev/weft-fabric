/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.ingame;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

import org.jetbrains.annotations.Nullable;

import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ChunkResult;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;

/** The feature ticking-chunks: a holder must always answer what its future says at that moment. */
final class TickingChunksTest {
	private static final int ROUNDS = 500_000;

	private final ServerLevel level;
	private final LevelChunk first;
	private final LevelChunk second;

	TickingChunksTest(ServerLevel level) {
		this.level = level;
		first = level.getChunk(0, 0);
		second = level.getChunk(1, 0);
	}

	/** Gets its result right after somebody has looked, as if another thread had just finished it. */
	private static final class LateFuture extends CompletableFuture<ChunkResult<LevelChunk>> {
		private final @Nullable LevelChunk chunk;

		LateFuture(@Nullable LevelChunk chunk) {
			this.chunk = chunk;
		}

		@Override
		public ChunkResult<LevelChunk> getNow(ChunkResult<LevelChunk> absent) {
			ChunkResult<LevelChunk> ret = super.getNow(absent);

			if (chunk == null) {
				completeExceptionally(new IllegalStateException("error of a worker"));
			} else {
				complete(ChunkResult.of(chunk));
			}

			return ret;
		}
	}

	String run() {
		waitsForTheFuture();
		noticesAnotherFuture();
		keepsNothingThatWasTooEarly();
		throwsTheErrorOfTheFuture();
		answersOtherThreads();
		return "6 kinds of futures, " + ROUNDS + " changes seen by another thread";
	}

	private ChunkHolder holder(CompletableFuture<ChunkResult<LevelChunk>> future) {
		ChunkHolder holder = new ChunkHolder(new ChunkPos(0, 0), 33, level, level.getLightEngine(), null, null);
		holder.tickingChunkFuture = future;
		return holder;
	}

	private static CompletableFuture<ChunkResult<LevelChunk>> done(LevelChunk chunk) {
		return CompletableFuture.completedFuture(ChunkResult.of(chunk));
	}

	private void waitsForTheFuture() {
		CompletableFuture<ChunkResult<LevelChunk>> future = new CompletableFuture<>();
		ChunkHolder holder = holder(future);
		expect(null, holder);
		future.complete(ChunkResult.of(first));
		expect(first, holder);
		future.complete(ChunkResult.of(second)); // too late, as in the game
		expect(first, holder);
	}

	private void noticesAnotherFuture() {
		CompletableFuture<ChunkResult<LevelChunk>> future = done(first);
		ChunkHolder holder = holder(future);
		expect(first, holder);
		holder.tickingChunkFuture = CompletableFuture.completedFuture(ChunkHolder.UNLOADED_LEVEL_CHUNK);
		expect(null, holder);
		holder.tickingChunkFuture = done(second);
		expect(second, holder);
		holder.tickingChunkFuture = new CompletableFuture<>();
		expect(null, holder);
		holder.tickingChunkFuture = future;
		expect(first, holder);
	}

	private void keepsNothingThatWasTooEarly() {
		ChunkHolder holder = holder(new LateFuture(first));
		check(holder.getTickingChunk() == null, "the chunk came before the future was done");
		expect(first, holder);
	}

	private void throwsTheErrorOfTheFuture() {
		ChunkHolder holder = holder(new LateFuture(null));
		holder.getTickingChunk();

		for (int i = 0; i < 2; i++) {
			try {
				LevelChunk chunk = holder.getTickingChunk();
				throw new AssertionError("expected the error of the future, got " + chunk);
			} catch (CompletionException expected) {
				check(expected.getCause() instanceof IllegalStateException, "another error: " + expected);
			}
		}
	}

	/** While the server thread replaces the future and asks, another thread asks all the time. */
	private void answersOtherThreads() {
		ChunkHolder holder = holder(done(first));
		CompletableFuture<Void> end = new CompletableFuture<>();

		CompletableFuture<Void> other = CompletableFuture.runAsync(() -> {
			while (!end.isDone()) {
				CompletableFuture<ChunkResult<LevelChunk>> before = holder.tickingChunkFuture;
				LevelChunk chunk = holder.getTickingChunk();
				if (before == holder.tickingChunkFuture) check(chunk == before.join().orElse(null), "another thread got the chunk of another future");
			}
		});

		for (int i = 0; i < ROUNDS; i++) {
			LevelChunk chunk = i % 2 == 0 ? first : second;
			holder.tickingChunkFuture = done(chunk);
			check(holder.getTickingChunk() == chunk, "the server thread got the chunk of another future");
		}

		end.complete(null);
		other.join();
	}

	/** Asks more than once, because the second answer comes from somewhere else. */
	private static void expect(@Nullable LevelChunk chunk, ChunkHolder holder) {
		for (int i = 0; i < 3; i++) {
			LevelChunk answer = holder.getTickingChunk();
			check(answer == chunk, "answer " + i + " is " + answer + " and not " + chunk);
		}
	}

	private static void check(boolean isRight, String message) {
		if (!isRight) throw new AssertionError(message);
	}
}
