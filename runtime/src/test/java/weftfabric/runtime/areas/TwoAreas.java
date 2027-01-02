/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.areas;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import org.jetbrains.annotations.Nullable;

import net.minecraft.server.level.ServerLevel;

/** A level with two areas. What their turns do is up to the test, and none of them asks to be alone. */
final class TwoAreas {
	/** In chunks, from one to the other. */
	static final int FAR = 64;

	final ServerLevel level = Hollow.level("here");
	final Land land = new Land();
	private final LevelGround ground = new LevelGround(level, land);

	/** @param chunkX where its area begins: 0 or {@link #FAR} */
	record Member(int chunkX, int number) { }

	/** The turns with an even number belong to the first area, the others to the second one. */
	void run(AreaForm form, int turns, Consumer<Member> turn) {
		Here.startGame(); // each test has a thread of its own
		ground.searchAreas();
		List<Member> members = new ArrayList<>();
		for (int number = 0; number < turns; number++) members.add(new Member(number % 2 * FAR, number));

		new Fork<>(ground, form, new Fork.Loop<Member>() {
			@Override
			public @Nullable Area areaOf(Member member) {
				return land.cellAt(member.chunkX, 0).area;
			}

			@Override
			public boolean isUnknown(Member member) {
				return false;
			}

			@Override
			public Fork.When ask(Member member, Area area) {
				return Fork.When.BESIDE;
			}

			@Override
			public void turn(Member member) {
				Here here = Here.get();
				if (here != null) here.startTurn(member, 0);
				turn.accept(member);
			}
		}, members).run();
	}

	/** Both areas have a turn, on one thread that is not the server thread, and then on two. */
	void runOnAreaThreads(Consumer<Member> turn) {
		run(AreaForm.HAND, 2, turn);
		run(AreaForm.THREADS, 2, turn);
	}
}
