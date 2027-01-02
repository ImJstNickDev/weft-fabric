/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.sharedstate;

import java.util.Arrays;

import org.objectweb.asm.tree.analysis.Value;

/** Where a value in a method can come from. {@code at} is always the number of an instruction of that method. */
sealed interface Origin {
	/** A parameter, or something in it. Number 0 is the object itself if the method is not static. */
	record Parameter(int number) implements Origin {
	}

	/** Made in this method: a new object, an array or a copy. */
	record Made(int at) implements Origin {
	}

	/** Taken out of something that was made in this method, for example an entry of a copied list. */
	record Inside(int at) implements Origin {
	}

	/** Read from a field, or something in what is kept there. */
	record Kept(String owner, String name) implements Origin {
	}

	/** The answer of a method that is not part of a library, or something in it. */
	record Answer(int at) implements Origin {
	}

	/** A lambda or a method reference. */
	record Function(int at) implements Origin {
	}

	/** A value on the stack or in a variable, with everything it can come from. Numbers come from nothing. */
	final class Sources implements Value {
		static final Sources PLAIN = new Sources(1);
		static final Sources WIDE = new Sources(2);

		final int size;
		final Origin[] from;

		Sources(int size, Origin... from) {
			this.size = size;
			this.from = from;
		}

		@Override
		public int getSize() {
			return size;
		}

		Sources with(Sources other) {
			Origin[] all = from;

			for (Origin origin : other.from) {
				if (!contains(origin)) {
					all = Arrays.copyOf(all, all.length + 1);
					all[all.length - 1] = origin;
				}
			}

			return all == from ? this : new Sources(size, all);
		}

		private boolean contains(Origin origin) {
			for (Origin other : from) {
				if (other.equals(origin)) return true;
			}

			return false;
		}

		@Override
		public boolean equals(Object other) {
			return other instanceof Sources sources && size == sources.size && from.length == sources.from.length && with(sources) == this;
		}

		@Override
		public int hashCode() {
			return size;
		}
	}
}
