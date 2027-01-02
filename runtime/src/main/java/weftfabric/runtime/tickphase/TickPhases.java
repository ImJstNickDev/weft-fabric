/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.tickphase;

import org.jetbrains.annotations.Nullable;
import weftfabric.launch.Features;
import weftfabric.runtime.Verify;
import weftfabric.runtime.mixin.tickphase.LoggersAccessor;
import weftfabric.runtime.mixin.tickphase.RulesAccessor;

/**
 * Carpet TIS Addition writes down which chunk, entity or block entity has its turn, for three loggers and for one rule
 * that names the place of a crash. While all of them are off, nobody reads it. The stages of the whole server are still
 * written down. So whoever switches a logger on finds the right stage, and only the rest of the turn from which a command
 * did that has no name.
 */
public final class TickPhases {
	private static final String FEATURE = "tis-tick-phases";
	private static final boolean ON = Features.isOn(FEATURE);
	private static final @Nullable Verify VERIFY = Features.isVerified(FEATURE) ? Verify.of(FEATURE) : null;

	private TickPhases() { }

	/** Whether the turn does not have to be written down. */
	public static boolean canSkip() {
		if (!ON || isWanted()) return false;
		if (VERIFY == null) return true;

		VERIFY.countComparison();
		return false;
	}

	/** Somebody reads what was written down. */
	public static void read() {
		if (VERIFY != null && !isWanted()) VERIFY.report(() -> "somebody reads the phase of the tick although everything that needs it is off");
	}

	/** Commands change these at any time. */
	private static boolean isWanted() {
		return RulesAccessor.weft$microTiming() || RulesAccessor.weft$yeetUpdateSuppressionCrash() || LoggersAccessor.weft$movement() || LoggersAccessor.weft$portalCreation();
	}
}
