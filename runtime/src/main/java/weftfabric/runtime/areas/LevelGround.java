/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.areas;

import java.util.ArrayList;
import java.util.List;

import org.jetbrains.annotations.Nullable;

import net.minecraft.server.level.ServerLevel;

/** The areas of a level while one of its loops is shared. */
final class LevelGround implements Fork.Ground {
	private final ServerLevel level;
	private final Land land;
	/** Null in tests of everything else. */
	private final @Nullable LevelNumbers numbers;
	/** What each area has for itself, by the number of the area. */
	private final List<Here> contexts = new ArrayList<>();
	private final List<Notes> notes = new ArrayList<>();
	private @Nullable Round round;
	/** Areas run, so nobody may change the tables of the level. Written only while all stand. */
	private boolean isFrozen;
	/** Of the fork that runs. */
	private RunCounts counts = new RunCounts();

	LevelGround(ServerLevel level, Land land) {
		this(level, land, null);
	}

	LevelGround(ServerLevel level, Land land, @Nullable LevelNumbers numbers) {
		this.level = level;
		this.land = land;
		this.numbers = numbers;
	}

	ServerLevel level() {
		return level;
	}

	@Override
	public Land land() {
		return land;
	}

	boolean isFrozen() {
		return isFrozen;
	}

	/** Null if no round is going on. */
	@Nullable Round round() {
		return round;
	}

	Here contextOf(Area area) {
		return contexts.get(area.number);
	}

	@Override
	public void open(@Nullable Round newRound) {
		if (newRound == null) {
			counts.endRound(round.threads());
			Newcomers.compare(contexts.stream().map(here -> here.newcomers).toList());
		} else {
			counts.startRound();
		}

		round = newRound;
		SafeStop.watchRound(newRound != null);
	}

	@Override
	public void searchAreas() {
		endSpawning(); // the numbers of the areas may change
		land.refresh();

		for (Area area : land.areas()) {
			if (area.number == contexts.size()) {
				Here here = new Here(this, area);
				contexts.add(here);
				notes.add(here.notes);
			} else {
				contexts.get(area.number).moveTo(area);
			}
		}
	}

	/** Mobs that came in the areas count for the level now. Only at rest and when no turn stands in the middle. */
	void endSpawning() {
		for (Here here : contexts) here.endSpawning();
	}

	@Override
	public void enter(Area area) {
		Here here = contextOf(area);
		Here.set(here);
		here.tally.startWork();
	}

	@Override
	public void leave() {
		Here here = Here.get();
		if (here != null) here.tally.endWork(isFrozen);
		Here.set(null);
	}

	@Override
	public void freeze() {
		if (numbers != null) numbers.lend(contexts);
		isFrozen = true;
	}

	/** Never throws: an exception of ours would end up in the middle of a turn that waits for the server thread. */
	@Override
	public void rest() {
		for (Here here : contexts) here.recentChunks.clear();
		isFrozen = false;
		if (numbers != null) numbers.takeBack(contexts); // before the notes, which may count on

		try {
			Notes.makeAll(notes);
		} catch (Throwable e) {
			report("What an area wanted to change in a table of the level has failed", e);
		}
	}

	@Override
	public void report(String fault) {
		report(fault, null);
		if (round != null) round.standStill();
	}

	private void report(String fault, @Nullable Throwable cause) {
		Guard.report(Crossing.Kind.FAULT_B, () -> fault + (level == null ? "" : " in " + level.dimension().location()), cause);
	}

	/** What happened in a fork that is over. */
	RunCounts endFork(Fork<?> fork) {
		RunCounts ret = counts;
		counts = new RunCounts();
		ret.forks = 1;
		ret.rounds = fork.rounds;
		ret.stops = fork.stops;
		ret.aloneTurns = fork.aloneTurns;
		for (Area area : land.areas()) fork.setNanosOf(area, contextOf(area).tally.roundNanos);
		for (Here here : contexts) here.countInto(ret);
		return ret;
	}

	/** The fork is over. */
	void giveLuckBack() {
		for (Here here : contexts) here.giveLuckBack();
	}

	@Override
	public boolean isStopped() {
		return Guard.isStopped();
	}
}
