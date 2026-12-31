/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.census;

/** Implemented by every dimension. */
public interface CensusLevel {
	/** The number of the dimension in the census. It never changes. */
	int weft$censusNumber();
}
