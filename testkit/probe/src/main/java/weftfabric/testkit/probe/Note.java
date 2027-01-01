/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.probe;

import java.util.function.Supplier;

import org.jetbrains.annotations.Nullable;

import net.minecraft.nbt.Tag;

/** The state of one thing: every value goes into the hash and, if there is a trace, into a line of text as well. */
final class Note {
	private final Hash hash = new Hash();
	private final String place;
	private final String name;
	@Nullable
	private final StringBuilder text = Trace.isActive() ? new StringBuilder() : null;

	Note(String place, String part, String key) {
		this.place = place;
		name = part + " " + key;
		hash.add(key);
	}

	Note add(String label, long value) {
		hash.add(value);
		return text(label, value);
	}

	Note add(String label, double value) {
		hash.add(value);
		return text(label, value);
	}

	Note add(String label, boolean value) {
		hash.add(value);
		return text(label, value);
	}

	Note add(String label, String value) {
		hash.add(value);
		return text(label, value);
	}

	Note add(String label, Tag value) {
		return add(label, Hash.of(value), () -> Trace.text(value));
	}

	/** For something whose text takes long to build. */
	Note add(String label, long hashOfValue, Supplier<String> value) {
		hash.add(hashOfValue);
		return text == null ? this : text(label, value.get());
	}

	private Note text(String label, Object value) {
		if (text != null) {
			text.append(' ').append(label).append('=').append(value);
		}

		return this;
	}

	/** The hash alone. */
	long hash() {
		return hash.value();
	}

	/** The hash. This also ends the line of text. */
	long value() {
		if (text != null) {
			Trace.state(place, name, text.toString());
		}

		return hash.value();
	}

	@Override
	public String toString() {
		return name + ":" + text;
	}
}
