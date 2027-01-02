/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.areas;

/** An entity that remembers which questions fit it, because that is asked before each of its turns. */
public interface AskedEntity extends TurnTaker {
	EntityKind weft$kind();

	Journey weft$journey();
}
