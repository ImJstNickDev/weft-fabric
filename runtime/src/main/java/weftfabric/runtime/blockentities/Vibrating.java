/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.blockentities;

/** A sensor or a shrieker. Mobs that listen do not have this. */
public interface Vibrating {
	void weft$noteVibration();
}
