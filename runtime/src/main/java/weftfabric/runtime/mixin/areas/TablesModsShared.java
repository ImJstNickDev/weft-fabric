/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.areas;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import weftfabric.launch.SharedState;
import weftfabric.runtime.areas.ModTables;

import net.minecraft.core.BlockPos;

/** What these mods work out at the first question. A second area that asks meanwhile has to wait until it is complete. */
abstract class TablesModsShared {
	/** A block or item of a mod that uses Puzzles Lib. */
	@Pseudo
	@Mixin(targets = "fuzs.puzzleslib.impl.init.LazyHolder", remap = false)
	abstract static class OfPuzzlesLib {
		@Shadow
		@SharedState.Lock(handlers = 0)
		private void bindHolder(boolean isNeeded) {
			throw new AssertionError();
		}
	}

	/** The places around a sponge, by distance. */
	@Pseudo
	@Mixin(targets = "fuzs.permanentsponges.util.LiquidAbsorptionHelper", remap = false)
	abstract static class OfPermanentSponges {
		@Shadow
		@SharedState.Lock(handlers = 0)
		public static List<BlockPos> getSpongeRadius(int distance) {
			throw new AssertionError();
		}
	}

	/** Blocks that come in several kinds. */
	@Pseudo
	@Mixin(targets = "mod.chiselsandbits.stateinfo.additional.StateVariantManager", remap = false)
	abstract static class OfChiselsAndBits {
		@Shadow
		@SharedState.Lock(handlers = 0)
		private void bakeProviders() {
			throw new AssertionError();
		}
	}

	/** Which block entities get a turn of Cardinal Components. Filled when the first one of a class appears, and read for each new one. */
	@Pseudo
	@Mixin(targets = "org.ladysnake.cca.internal.block.StaticBlockComponentPlugin", remap = false)
	abstract static class OfCardinalBlocks {
		@Shadow
		@Final
		@SharedState.Replace(by = ModTables.class, method = "concurrent", count = 1)
		private Set<?> clientTicking;
		@Shadow
		@Final
		@SharedState.Replace(by = ModTables.class, method = "concurrent", count = 1)
		private Set<?> serverTicking;
	}

	/** Cardinal Components counts how often it has warned. */
	@Pseudo
	@Mixin(targets = "org.ladysnake.cca.internal.base.ComponentsInternals", remap = false)
	abstract static class OfCardinalWarnings {
		@Shadow
		@SharedState.Lock(handlers = 0)
		public static void logDeserializationWarnings(Collection<String> missing) {
			throw new AssertionError();
		}
	}

	/** A setting that is only understood when somebody asks for it. */
	@Pseudo
	@Mixin(targets = "me.fzzyhmstrs.fzzy_config.validation.ValidatedLazyField", remap = false)
	abstract static class OfFzzyConfig {
		@Shadow
		@SharedState.Lock(handlers = 0)
		protected Object getStoredValue() {
			throw new AssertionError();
		}
	}

	/** What a player may do with Axiom, asked once per tick, also for his arrows. */
	@Pseudo
	@Mixin(targets = "com.moulberry.axiom.AxiomServer", remap = false)
	abstract static class OfAxiom {
		@Shadow
		@Final
		@SharedState.Replace(by = ModTables.class, method = "concurrent", count = 1)
		private static Map<?, ?> playerPermissions;
	}
}
