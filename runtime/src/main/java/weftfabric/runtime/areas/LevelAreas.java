/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.areas;

import java.util.List;
import java.util.function.Consumer;

import org.jetbrains.annotations.Nullable;
import weftfabric.runtime.chunklist.ChunkLists;
import weftfabric.runtime.mixin.areas.ContextEntityAccessor;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.NaturalSpawner.SpawnState;
import net.minecraft.world.level.chunk.LevelChunk;

/** The areas of one level. It keeps the land, and it watches each turn of the two loops that the engine would share. */
public final class LevelAreas {
	/** What the game does with a chunk in which mobs may spawn. */
	public interface SpawningTurn {
		/** @param state the numbers of mobs that this turn sees and changes */
		void run(LevelChunk chunk, SpawnState state);
	}

	private final ServerLevel level;
	/** The engine never shares the loops of the End, where all meet at the dragon. */
	private final boolean isWatched;
	private final Land land = new Land();
	/** Null if the areas are only watched. */
	private final @Nullable LevelGround ground;
	/** Where the turns get their luck from if the areas run side by side. Not from the level, so that it stays as in a level with one area. */
	private final RandomSource luck = RandomSource.create();
	/** The turns of the chunks in this tick. Null if vanilla runs them. */
	private @Nullable ChunkLoop chunkLoop;
	private @Nullable Questions questions;
	/** Exists while one of the loops runs. */
	private @Nullable CountedTurn here;

	public LevelAreas(ServerLevel level) {
		this.level = level;
		this.isWatched = level.dimension() != Level.END;
		this.ground = Areas.FORM == null ? null : new LevelGround(level, land, new LevelNumbers(level, ContextEntityAccessor.weft$counter()));
	}

	public static LevelAreas of(ServerLevel level) {
		return ((LandLevel) level).weft$areas();
	}

	/** From now on the chunk can be used. That can be said twice. */
	public void join(LevelChunk chunk) {
		TurnTaker place = (TurnTaker) chunk;
		if (place.weft$cell() != null) return;

		place.weft$setCell(land.join(chunk.getPos().x, chunk.getPos().z, chunk));
		if (LandCheck.ON) checkLand();
	}

	public void leave(LevelChunk chunk) {
		TurnTaker place = (TurnTaker) chunk;
		if (place.weft$cell() == null) return;

		land.leave(chunk.getPos().x, chunk.getPos().z, place.weft$cell());
		place.weft$setCell(null);
		if (LandCheck.ON) checkLand();
	}

	private void checkLand() {
		if (here != null && here.isTurnOpen()) return; // nobody may change his area in the middle of a turn, so the next one does it

		if (land.hasChanged()) {
			refreshLand();
		} else {
			LandCheck.compare(level, land);
		}
	}

	/** Searches the areas again. If that happens in the middle of a loop, the engine has to start over with the turns that are left. */
	private void refreshLand() {
		if (here != null) here.endFork();
		land.refresh();

		Counts.LevelCount count = count();
		count.searches++;
		if (here != null) count.searchesInLoop++;
		if (LandCheck.ON) LandCheck.compare(level, land);
	}

	private Counts.LevelCount count() {
		return AreaCount.counts().level(level.dimension().location().toString());
	}

	/** Once for each measured tick. */
	void countLand() {
		Counts.LevelCount count = count();
		count.areas += land.areas().size();
		count.chunks += land.chunkCount();
		count.players += level.players().size();
	}

	List<String> describePlaces() {
		return DearestPlaces.describe(level, land);
	}

	private CountedTurn startLoop() {
		if (land.hasChanged()) refreshLand();
		if (questions == null) questions = new Questions(level, land);
		return here = new CountedTurn(level, land);
	}

	private void endLoop() {
		if (here == null) return;

		here.endFork();
		here.close();
		here = null;
	}

	/** Whether the areas may run side by side in the loop that is about to start. */
	private boolean isShared() {
		if (ground == null || !isWatched || Guard.isStopped() || !QuietCheck.isQuiet(level)) return false;
		if (questions == null) questions = new Questions(level, land);

		ground.searchAreas();
		if (!land.isDivided()) return false;

		FirstQuestions.ask();
		return true;
	}

	private <T> void run(Fork.Loop<T> loop, List<T> members, RunCounts counts) {
		Fork<T> fork = new Fork<>(ground, Areas.FORM, loop, members);
		fork.run();
		ground.giveLuckBack();
		counts.add(ground.endFork(fork));
	}

	/** The loop over the entities of this level. {@code loop} is the one of the game and calls what it gets for each of them. */
	public void tickEntities(Consumer<Entity> turn, Consumer<Consumer<Entity>> loop) {
		if (Areas.SHARES_ENTITIES && isShared()) {
			CollectedEntities entities = new CollectedEntities();
			loop.accept(entities);
			run(new EntityLoop(this, land, turn, luck.nextLong()), entities.all, AreaCount.counts().entityRuns);
		} else if (Areas.FORM == null) {
			loop.accept(watchEntities(turn));
			endLoop();
		} else {
			loop.accept(turn);
		}
	}

	/** Before the first of the two loops over chunks. */
	public void startChunks() {
		chunkLoop = (Areas.SHARES_SPAWNING || Areas.SHARES_GROWTH) && isShared() ? new ChunkLoop(ground, ChunkLists.of(level), luck.nextLong()) : null;
	}

	/** The first loop: mobs may spawn in the chunk. If areas do that side by side, it happens in {@link #tickChunks}. */
	public void tickSpawningChunk(LevelChunk chunk, SpawnState state, SpawningTurn turn) {
		if (chunkLoop != null && Areas.SHARES_SPAWNING) {
			chunkLoop.addSpawning(chunk, state, turn);
		} else if (Areas.FORM == null) {
			beginSpawning(chunk);

			try {
				turn.run(chunk, state);
			} finally {
				endSpawning();
			}
		} else {
			turn.run(chunk, state);
		}
	}

	/** The second loop, in which plants grow. Vanilla does nothing between the two. */
	public void tickChunks(Consumer<LevelChunk> turn, Consumer<Consumer<LevelChunk>> loop) {
		ChunkLoop shared = chunkLoop;
		chunkLoop = null;

		if (shared != null) {
			shared.begin();
			if (Areas.SHARES_GROWTH) shared.addGrowing(turn, loop);
			run(shared, shared.members(), AreaCount.counts().chunkRuns);
			shared.end();
			if (!Areas.SHARES_GROWTH) loop.accept(turn);
		} else if (Areas.FORM == null) {
			loop.accept(watchChunks(turn));
			endLoop();
		} else {
			loop.accept(turn);
		}
	}

	/** Watches each turn of the loop over the entities. */
	private Consumer<Entity> watchEntities(Consumer<Entity> loop) {
		if (!isWatched) return loop;

		CountedTurn turns = startLoop();
		return entity -> {
			if (isIdle(entity) && !turns.isMeasured()) {
				loop.accept(entity);
				return;
			}

			begin(turns, entity);

			try {
				loop.accept(entity);
			} finally {
				turns.end();
			}
		};
	}

	/** Watches each turn of the loop over the chunks that get random ticks. The engine puts it into one fork with the loop before it. */
	private Consumer<LevelChunk> watchChunks(Consumer<LevelChunk> loop) {
		if (!isWatched) return loop;

		CountedTurn turns = here == null ? startLoop() : here;
		turns.startRandomTicks();
		return chunk -> {
			begin(turns, chunk);

			try {
				loop.accept(chunk);
			} finally {
				turns.end();
			}
		};
	}

	/** The turn of a chunk in which mobs may spawn. */
	private void beginSpawning(LevelChunk chunk) {
		if (!isWatched) return;

		begin(here == null ? startLoop() : here, chunk);
	}

	private void endSpawning() {
		if (isWatched) here.end();
	}

	private void begin(CountedTurn turns, LevelChunk chunk) {
		if (land.hasChanged()) refreshLand();
		turns.begin((TurnTaker) chunk, chunk.getPos());
	}

	private void begin(CountedTurn turns, Entity entity) {
		if (land.hasChanged()) refreshLand();

		Cell cell = land.cellOf(entity);
		turns.begin((TurnTaker) entity, entity.chunkPosition());
		Reason reason = whyAlone(entity, cell == null ? null : cell.area);
		if (reason != null) turns.becomeAlone(reason);
	}

	/** Why the turn of this entity has to be alone, null if it may run beside other areas. */
	@Nullable Reason whyAlone(Entity entity, @Nullable Area area) {
		if (entity.isRemoved() || isRiding(entity)) return null; // the game passes over it
		if (area == null) return Reason.NO_LAND;

		Reason reason = QuestionCheck.ON ? QuestionCheck.ask(questions, entity, area) : questions.whyAlone(entity, area);
		return reason != null && isPassedOver(entity) ? null : reason;
	}

	/** Then it takes its turn together with its vehicle. */
	private static boolean isRiding(Entity entity) {
		Entity vehicle = entity.getVehicle();
		return vehicle != null && !vehicle.isRemoved() && vehicle.hasPassenger(entity);
	}

	/** Whether nothing happens in its turn. */
	private static boolean isIdle(Entity entity) {
		return ((AskedEntity) entity).weft$kind() == EntityKind.IDLE && !entity.isVehicle();
	}

	/** Whether it is too far from all players for a turn, or the time stands still. */
	private boolean isPassedOver(Entity entity) {
		if (level.tickRateManager().isEntityFrozen(entity)) return true;
		return !(entity instanceof ServerPlayer) && !level.getChunkSource().chunkMap.getDistanceManager().inEntityTickingRange(entity.chunkPosition().toLong());
	}
}
