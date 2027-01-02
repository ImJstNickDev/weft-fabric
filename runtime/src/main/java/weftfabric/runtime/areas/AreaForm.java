/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.areas;

import java.util.random.RandomGenerator;

/** Who runs the areas. The world must not show any difference, so each form finds another kind of mistake. */
enum AreaForm implements Fork.Form {
	/** The server thread, one area after the other. */
	ONE,
	/** The server thread, a few turns of one area and then a few of another one. Shows who relies on an order between areas. */
	SHUFFLED,
	/** One area thread. Nothing happens at the same time, but whoever takes it for the server thread is wrong. */
	HAND,
	/** As many area threads as the owner wants. */
	THREADS;

	/** With {@link #THREADS}. */
	static final int MOST_THREADS = Math.clamp(Integer.getInteger("weftfabric.areas.threads", 4), 1, 16);
	private static final int MOST_TURNS = 8;
	private static final AreaThreads AREA_THREADS = new AreaThreads();
	private static final RandomGenerator LUCK = RandomGenerator.getDefault();

	@Override
	public int threads(int areas) {
		return switch (this) {
		case ONE, SHUFFLED -> 0;
		case HAND -> AREA_THREADS.wake(1);
		case THREADS -> AREA_THREADS.wake(Math.min(areas, MOST_THREADS));
		};
	}

	@Override
	public void run(Round round) {
		if (round.threads() > 0) {
			AREA_THREADS.run(round);
		} else if (this == SHUFFLED) {
			round.runHere(LUCK, MOST_TURNS);
		} else {
			round.runHere();
		}
	}

	@Override
	public int pieces(int size, int fewest) {
		return this != THREADS || size < fewest || Guard.isStopped() ? 1 : MOST_THREADS;
	}

	@Override
	public void close() {
		AREA_THREADS.sleep();
	}
}
