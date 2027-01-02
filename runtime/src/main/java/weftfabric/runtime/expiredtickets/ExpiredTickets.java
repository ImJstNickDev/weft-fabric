/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.expiredtickets;

import org.jetbrains.annotations.Nullable;
import weftfabric.launch.Features;
import weftfabric.runtime.Verify;

/** Whether a chunk does something else after some of its tickets have run out. */
public final class ExpiredTickets {
	private static final String FEATURE = "expired-tickets";
	private static final @Nullable Verify VERIFY = Features.isVerified(FEATURE) ? Verify.of(FEATURE) : null;
	public static final boolean IS_VERIFIED = VERIFY != null;

	private ExpiredTickets() { }

	/**
	 * In verify mode the answer is always yes, as in the game.
	 *
	 * @param before the lowest level of all its tickets, only known in verify mode
	 * @param leaving the lowest level of those that ran out
	 * @param left the lowest level of the others
	 */
	public static boolean changeLevel(int before, int leaving, int left) {
		boolean isLower = leaving < left;
		if (VERIFY == null) return isLower;

		VERIFY.compare(before != left, isLower, () -> "level " + before + ", then " + left + " without " + leaving);
		return true;
	}
}
