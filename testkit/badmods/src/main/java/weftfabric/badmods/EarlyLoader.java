/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.badmods;

import net.minecraft.util.StringUtil;

import net.fabricmc.loader.api.entrypoint.PreLaunchEntrypoint;

/** Uses the game before it starts. Mods should not do that, but some do. */
public final class EarlyLoader implements PreLaunchEntrypoint {
	@Override
	public void onPreLaunch() {
		StringUtil.isNullOrEmpty("");
		Trace.run("pre-launch");
	}
}
