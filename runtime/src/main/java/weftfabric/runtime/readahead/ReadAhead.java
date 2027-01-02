/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.readahead;

import java.util.Collection;
import java.util.Iterator;
import java.util.Locale;
import java.util.function.Consumer;

import com.mojang.logging.LogUtils;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import weftfabric.launch.Features;
import weftfabric.runtime.Verify;
import weftfabric.runtime.areas.CollectedEntities;
import weftfabric.runtime.farmobs.FarMobs;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Interaction;
import net.minecraft.world.entity.Marker;

/**
 * A turn follows one pointer after another through dozens of small objects, and the processor waits for the memory almost every time. Read
 * for eight entities in a row without anything in between, their objects are fetched at the same time. The values are not used.
 *
 * <p>A small form of Weft's EntityAhead (weft/entity/EntityAhead.java, GPL-3.0). With {@code -Dweftfabric.read-ahead.compare=true} it is
 * only on in every second 200 ticks, and the log has the averages of both when the server stops.
 */
public final class ReadAhead {
	private static final Logger LOGGER = LogUtils.getLogger();
	private static final String FEATURE = "read-ahead";
	private static final boolean ON = Features.isOn(FEATURE);
	private static final @Nullable Verify VERIFY = Features.isVerified(FEATURE) ? Verify.of(FEATURE) : null;
	private static final boolean COMPARE = Boolean.getBoolean("weftfabric.read-ahead.compare");

	private static final int GROUP = 8;
	/** Measured: below this the entities stay in the cache of the processor anyway, and reading ahead costs more than it brings. */
	private static final int LEAST = 1000;
	private static final int PERIOD = 200;
	private static final int WARM_UP = 1200;
	/** The sum is only stored if it has this value. So the JIT cannot leave out the reads, and threads do not fight for the field. */
	private static final int NEVER = 0x5EED_1234;
	private static int sink;

	private final long[] nanos = new long[2];
	private final int[] ticks = new int[2];

	/** Every entity. */
	public interface OfEntity {
		/** Reads from all parts of the object itself. */
		int weft$readFields();

		/** Reads from the objects behind its fields. */
		int weft$readParts();

		/** Reads what is behind those. */
		int weft$readValues();
	}

	/** Every mob, in addition. */
	public interface OfMob {
		int weft$readMobFields();

		int weft$readMobParts();

		int weft$readMobValues();
	}

	/** An object with a list of small objects behind it. */
	public interface OfList {
		int weft$read();
	}

	/**
	 * Gives every entity its turn.
	 *
	 * @param entities the same that {@code loop} walks through, in the same order
	 */
	public void run(ServerLevel level, Collection<Entity> entities, Consumer<Entity> turn, Consumer<Consumer<Entity>> loop) {
		boolean isShared = turn instanceof CollectedEntities; // nobody has his turn here, and the areas do not read ahead

		if (!ON || isShared || entities.size() < LEAST) {
			loop.accept(turn);
			return;
		}

		if (!COMPARE) {
			loop.accept(new Group(entities.iterator(), turn));
			return;
		}

		int tick = level.getServer().getTickCount();
		int with = tick / PERIOD % 2;
		long start = System.nanoTime();
		loop.accept(with == 1 ? new Group(entities.iterator(), turn) : turn);

		if (tick >= WARM_UP) {
			nanos[with] += System.nanoTime() - start;
			ticks[with]++;
		}
	}

	/** When the level closes. */
	public void report(ServerLevel level) {
		if (ON && COMPARE && ticks[0] > 0 && ticks[1] > 0) {
			LOGGER.info("[weft-fabric] read-ahead in {}: {} ms per tick with it ({} ticks), {} ms without it ({} ticks)", level.dimension().location(),
					average(1), ticks[1], average(0), ticks[0]);
		}
	}

	private String average(int with) {
		return String.format(Locale.ROOT, "%.3f", nanos[with] / 1e6 / ticks[with]);
	}

	/** Walks some steps before the loop. */
	static final class Group implements Consumer<Entity> {
		private final Iterator<Entity> ahead;
		private final Consumer<Entity> turn;
		private final Entity[] group = new Entity[GROUP];
		private int size;
		private int next;

		Group(Iterator<Entity> ahead, Consumer<Entity> turn) {
			this.ahead = ahead;
			this.turn = turn;
		}

		@Override
		public void accept(Entity entity) {
			if (next == size) readNext();
			if (VERIFY != null) VERIFY.compare(true, next < size && group[next] == entity, () -> entity + " was not read ahead");

			next++;
			turn.accept(entity);
		}

		private void readNext() {
			next = 0;
			size = 0;
			while (size < GROUP && ahead.hasNext()) group[size++] = ahead.next();

			try {
				int sum = read(group, size);
				if (sum == NEVER) sink = sum;
			} catch (RuntimeException e) {
				// a mob of a mod can lack an object that the mobs of the game have: if it needs it, it fails in its own turn as always
			}
		}
	}

	private static int read(Entity[] group, int size) {
		int sum = sink;

		for (int i = 0; i < size; i++) {
			sum += ((OfEntity) group[i]).weft$readFields();
			if (group[i] instanceof OfMob mob) sum += mob.weft$readMobFields();
		}

		for (int i = 0; i < size; i++) {
			if (!needsMore(group[i])) continue;

			sum += ((OfEntity) group[i]).weft$readParts();
			if (group[i] instanceof OfMob mob) sum += mob.weft$readMobParts();
		}

		for (int i = 0; i < size; i++) {
			if (!needsMore(group[i])) continue;

			sum += ((OfEntity) group[i]).weft$readValues();
			if (group[i] instanceof OfMob mob) sum += mob.weft$readMobValues();
		}

		return sum;
	}

	/** Not for those who do nothing, and hardly any mob wakes up just now. */
	private static boolean needsMore(Entity entity) {
		if (entity instanceof FarMobs.Sleeper mob) return mob.weft$sleep() == null || !mob.weft$sleep().isAsleep();

		return entity.getClass() != Marker.class && entity.getClass() != Interaction.class;
	}
}
