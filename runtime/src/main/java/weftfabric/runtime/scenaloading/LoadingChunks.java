/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.scenaloading;

import java.util.function.Supplier;

import org.jetbrains.annotations.Nullable;
import weftfabric.launch.Features;
import weftfabric.runtime.Verify;

import net.minecraft.server.level.ChunkHolder;
import net.minecraft.world.level.chunk.LevelChunk;

/**
 * scena, a library inside of Chisels &amp; Bits, hands out a chunk that is just being loaded. To find it, it looks up the
 * holder of every chunk that somebody asks for, and then the game does the same. Mostly no chunk is being loaded.
 */
public final class LoadingChunks {
	private static final String FEATURE = "scena-loading";
	private static final boolean ON = Features.isOn(FEATURE);
	private static final @Nullable Verify VERIFY = Features.isVerified(FEATURE) ? Verify.of(FEATURE) : null;

	private LoadingChunks() { }

	/** The chunks of a level. */
	public interface Level {
		/** How many holders of the level have a chunk that is being loaded. Only changed on the thread of the level. */
		void weft$addLoading(int change);
	}

	/** What scena adds to a holder. */
	public interface Holder {
		@Nullable
		LevelChunk scena$getCurrentlyLoading();
	}

	/** Null means the same to scena as a holder without such a chunk. */
	public static @Nullable ChunkHolder holder(int loading, Supplier<ChunkHolder> original) {
		if (!ON || loading != 0) return original.get();
		if (VERIFY == null) return null;

		ChunkHolder expected = original.get();
		VERIFY.compare(expected == null || ((Holder) expected).scena$getCurrentlyLoading() == null, true, () -> expected.getPos() + " is being loaded and was not counted");
		return expected;
	}
}
