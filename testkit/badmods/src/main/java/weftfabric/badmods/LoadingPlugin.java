/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.badmods;

import net.minecraft.util.Tuple;

/** Uses a class of the game while Mixin still prepares its configs. Mods should not do that, but some do. */
public final class LoadingPlugin extends NoPlugin {
	@Override
	public void onLoad(String mixinPackage) {
		new Tuple<>("", "");
	}
}
