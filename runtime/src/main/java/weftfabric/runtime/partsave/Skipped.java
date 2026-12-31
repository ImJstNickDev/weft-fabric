/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.partsave;

import com.mojang.serialization.Codec;

import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.level.storage.ValueOutput;

/** Never executed, see docs/architecture.md. */
final class Skipped {
	private Skipped() { }

	static <T> void methods(TagValueOutput output, ValueOutput.TypedOutputList<T> list, Codec<T> codec, T value) {
		output.store("", codec, value);
		list.add(value);
	}
}
