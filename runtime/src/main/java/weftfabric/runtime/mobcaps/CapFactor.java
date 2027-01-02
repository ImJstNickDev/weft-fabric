/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mobcaps;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import org.jetbrains.annotations.Nullable;
import weftfabric.launch.Features;
import weftfabric.runtime.Verify;

/**
 * Carpet multiplies every mob cap by 2 to the power of a number that only its command /spawn mobcaps changes. It is 0
 * until then, and the power is calculated again for every chunk, player and kind of mob.
 */
public final class CapFactor {
	private static final String FEATURE = "carpet-mob-caps";
	private static final boolean ON = Features.isOn(FEATURE);
	private static final @Nullable Verify VERIFY = Features.isVerified(FEATURE) ? Verify.of(FEATURE) : null;

	private CapFactor() { }

	public static double power(double base, double exponent, Operation<Double> original) {
		if (!ON || exponent != 0) return original.call(base, exponent);
		if (VERIFY == null) return 1;

		double expected = original.call(base, exponent);
		VERIFY.compare(expected == 1, true, () -> base + " to the power of " + exponent + " is " + expected);
		return expected;
	}
}
