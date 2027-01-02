/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.areas;

import java.util.ArrayList;
import java.util.List;

import org.jetbrains.annotations.Nullable;

/** Areas far from each other, for the tests of what features keep for a whole level. */
public final class SideBySide {
	/** From the first chunk of one area to that of the next. */
	public static final int CHUNKS_APART = 64;

	private final boolean onThreads;
	private final Land land = new Land();
	private final LevelGround ground = new LevelGround(null, land);

	private record Turn(int area, Runnable work) { }

	/** @param onThreads otherwise one thread does everything, one area after the other */
	public SideBySide(int areas, boolean onThreads) {
		this.onThreads = onThreads;
		for (int area = 0; area < areas; area++) land.join(area * CHUNKS_APART, 0, null);
		Here.startGame();
	}

	/** Gives each area its turns. All of that is one round. */
	public void run(List<List<Runnable>> turnsOfAreas) {
		List<Turn> turns = new ArrayList<>();

		for (int area = 0; area < turnsOfAreas.size(); area++) {
			for (Runnable work : turnsOfAreas.get(area)) turns.add(new Turn(area, work));
		}

		new Fork<>(ground, onThreads ? AreaForm.THREADS : AreaForm.ONE, new Fork.Loop<Turn>() {
			@Override
			public @Nullable Area areaOf(Turn turn) {
				return land.cellAt(turn.area * CHUNKS_APART, 0).area;
			}

			@Override
			public boolean isUnknown(Turn turn) {
				return false;
			}

			@Override
			public Fork.When ask(Turn turn, Area area) {
				return Fork.When.BESIDE;
			}

			@Override
			public void turn(Turn turn) {
				turn.work.run();
			}
		}, turns).run();
	}
}
