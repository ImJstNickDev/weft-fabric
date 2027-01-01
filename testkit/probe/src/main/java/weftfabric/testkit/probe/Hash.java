/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.probe;

import java.util.Map;

import weftfabric.testkit.agent.Streams;

import net.minecraft.nbt.CollectionTag;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.LongArrayTag;
import net.minecraft.nbt.NumericTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;

/** A 64 bit hash of a sequence of values, the same in every JVM. */
final class Hash {
	private long state = 1;

	Hash add(long value) {
		state = Streams.mix(state * 31 + value);
		return this;
	}

	Hash add(double value) {
		return add(Double.doubleToRawLongBits(value));
	}

	Hash add(boolean value) {
		return add(value ? 1 : 2);
	}

	Hash add(String value) {
		return add((long) value.length() << 32 ^ value.hashCode());
	}

	/** Without the final mixing after every value, for large arrays. */
	Hash add(long[] values) {
		long sum = values.length;

		for (long value : values) {
			sum = (Long.rotateLeft(sum, 5) ^ value) * 0x9E3779B97F4A7C15L;
		}

		return add(sum);
	}

	long value() {
		return state;
	}

	/** The value so far; the next sequence starts from nothing. */
	long take() {
		long value = state;
		state = 1;
		return value;
	}

	/** The order of the keys in a compound does not matter, the order in a list does. */
	static long of(Tag tag) {
		Hash hash = new Hash().add(tag.getId());

		if (tag instanceof CompoundTag compound) {
			long entries = 0;

			for (Map.Entry<String, Tag> entry : compound.entrySet()) {
				entries += new Hash().add(entry.getKey()).add(of(entry.getValue())).value();
			}

			hash.add(entries);
		} else if (tag instanceof LongArrayTag array) {
			hash.add(array.getAsLongArray());
		} else if (tag instanceof CollectionTag list) {
			for (Tag element : list) {
				hash.add(of(element));
			}
		} else if (tag instanceof NumericTag number) {
			hash.add(number.doubleValue()).add(number.longValue());
		} else if (tag instanceof StringTag string) {
			hash.add(string.value());
		}

		return hash.value();
	}
}
