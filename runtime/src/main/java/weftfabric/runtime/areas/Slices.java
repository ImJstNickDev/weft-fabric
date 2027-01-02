/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.areas;

import java.util.Arrays;

/**
 * A long loop that only reads, cut into pieces for the area threads. Only while everything is at rest. Apart from what belongs to
 * its own entity nobody may change anything in there, so it makes no difference who is first.
 */
public final class Slices {
	private static final Round.Rest NOTHING_TO_DO = new Round.Rest() {
		@Override
		public void begin() { }

		@Override
		public boolean end() {
			return true;
		}
	};

	/** Does everything from one number to the one before another. */
	public interface Work {
		void run(int slice, int from, int to);
	}

	private Slices() { }

	/**
	 * Into how many pieces to cut it.
	 *
	 * @param fewest for a shorter loop the server thread is done before the others are awake
	 */
	public static int count(int size, int fewest) {
		return Areas.FORM == null ? 1 : Areas.FORM.pieces(size, fewest);
	}

	/** Returns when all of it is done. */
	public static void run(int size, int slices, Work work) {
		if (slices == 1) {
			work.run(0, 0, size);
			return;
		}

		Slice[] parts = new Slice[slices];
		Arrays.setAll(parts, number -> new Slice(number, (int) ((long) size * number / slices), (int) ((long) size * (number + 1) / slices), work));

		try {
			AreaForm.THREADS.run(new Round(parts, AreaForm.THREADS.threads(slices), NOTHING_TO_DO));
		} finally {
			AreaForm.THREADS.close();
		}
	}

	private static final class Slice implements Round.Part {
		private final int number, from, to;
		private final Work work;
		private boolean isDone;

		private Slice(int number, int from, int to, Work work) {
			this.number = number;
			this.from = from;
			this.to = to;
			this.work = work;
		}

		@Override
		public boolean turn() {
			if (isDone) return false;

			isDone = true;
			work.run(number, from, to);
			return true;
		}

		@Override
		public int order() {
			return number;
		}
	}
}
