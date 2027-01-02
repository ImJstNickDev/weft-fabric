/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import weftfabric.launch.SharedState;
import weftfabric.runtime.SharedAnswers;

import net.minecraft.server.MinecraftServer;
import net.minecraft.util.ExceptionCollector;
import net.minecraft.util.Tuple;

/** Declarations that cannot work, each one for a feature of its own. */
final class BadShared {
	private BadShared() { }

	/** The game has one write. */
	@Mixin(ExceptionCollector.class)
	abstract static class Miscounted {
		@Shadow
		@SharedState.Check(by = SharedAnswers.class, method = "never", count = 2)
		private Throwable result;
	}

	/** The numbers are right for the game alone, but SharedUserMixin reads the field too. */
	@Mixin(MinecraftServer.class)
	abstract static class ForeignRead {
		@Shadow
		@SharedState.Context(by = SharedAnswers.class, read = "neverRead", reads = 3, write = "never", writes = 4)
		private int ticksUntilAutosave;
	}

	@Mixin(MinecraftServer.class)
	abstract static class NoMember {
		@Shadow
		@SharedState.Lock
		abstract void thisMethodDoesNotExist();
	}

	/** Belongs to a mod that is not installed. */
	@Pseudo
	@Mixin(targets = "no.such.Ledger", remap = false)
	abstract static class NoClass {
		@Shadow(remap = false)
		@SharedState.Lock
		abstract void put();
	}

	/** LoadingPlugin uses this class before anybody can change it. */
	@Mixin(Tuple.class)
	abstract static class Early {
		@Shadow
		@SharedState.Lock
		public abstract Object getA();
	}
}
