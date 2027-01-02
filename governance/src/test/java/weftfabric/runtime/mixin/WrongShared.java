/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin;

import java.util.List;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import weftfabric.launch.SharedState;
import weftfabric.runtime.Runs;
import weftfabric.testgame.Block;
import weftfabric.testgame.Lamp;
import weftfabric.testgame.Log;

/** Declarations that cannot work, each one for a feature of its own. */
final class WrongShared {
	private WrongShared() { }

	/** The mod of this test has two handlers in this method. */
	@Mixin(Block.class)
	abstract static class Miscounted {
		@Shadow
		@SharedState.Lock(handlers = 1)
		protected abstract void hidden();
	}

	/** This class is loaded before there are any mixins. */
	@Mixin(Log.class)
	abstract static class Late {
		@Shadow
		@SharedState.Replace(by = Runs.class, method = "same", count = 1)
		private static List<String> LINES;
	}

	/** A class inside of a mixin of the other mod uses this field. */
	@Mixin(Lamp.class)
	abstract static class Nested {
		@Shadow
		@SharedState.Check(by = Runs.class, method = "beforeSwitch", count = 1)
		public static boolean isLit;
	}

	/** The same class uses this one, but in its code it is a field of the mixin. */
	@Mixin(Block.class)
	abstract static class NestedShadow {
		@Shadow
		@SharedState.Check(by = Runs.class, method = "beforeSwitch", count = 0)
		static boolean isQuiet;
	}

	@Mixin(targets = "no.such.Mod")
	abstract static class NoClass {
		@Shadow
		@SharedState.Lock
		abstract void run();
	}
}
