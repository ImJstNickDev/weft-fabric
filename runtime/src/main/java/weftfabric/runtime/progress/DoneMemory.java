/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.progress;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import org.jetbrains.annotations.Nullable;

import weftfabric.launch.Features;
import weftfabric.runtime.Verify;

/**
 * Whether an advancement is complete. Vanilla looks up every criterion again on each call, which is slow for "any of 500"
 * advancements that commands ask about on every tick.
 */
public final class DoneMemory {
	private static final String FEATURE = "advancement-done";
	private static final boolean ON = Features.isOn(FEATURE);
	private static final @Nullable Verify VERIFY = Features.isVerified(FEATURE) ? Verify.of(FEATURE) : null;

	private boolean known;
	private boolean done;

	/** A criterion that tells the memory of its advancement when it is granted or revoked. */
	public interface Part {
		void weft$belongsTo(DoneMemory memory);
	}

	public void forget() {
		known = false;
	}

	public boolean recall(Iterable<?> criteria, Operation<Boolean> original) {
		if (!ON) return original.call();

		if (!known) {
			for (Object criterion : criteria) ((Part) criterion).weft$belongsTo(this);
			done = original.call();
			known = true;
			return done;
		}

		return VERIFY == null ? done : VERIFY.compare(original.call(), done, () -> criteria.toString());
	}
}
