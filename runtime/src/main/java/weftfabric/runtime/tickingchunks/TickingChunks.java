/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.tickingchunks;

import org.jetbrains.annotations.Nullable;
import weftfabric.launch.Features;
import weftfabric.runtime.Verify;

/** The chunk that a holder has ready for ticks. The loops over all chunks ask each holder several times per tick. */
public final class TickingChunks {
	private static final String FEATURE = "ticking-chunks";
	public static final @Nullable Verify VERIFY = Features.isVerified(FEATURE) ? Verify.of(FEATURE) : null;

	private TickingChunks() { }
}
