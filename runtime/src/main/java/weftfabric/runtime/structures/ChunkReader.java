/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.structures;

import java.util.Optional;
import java.util.concurrent.CompletableFuture;

import net.minecraft.nbt.CompoundTag;

/** Reads the saved form of a chunk without making the server wait. */
@FunctionalInterface
public interface ChunkReader {
	CompletableFuture<Optional<CompoundTag>> read(long chunk);
}
