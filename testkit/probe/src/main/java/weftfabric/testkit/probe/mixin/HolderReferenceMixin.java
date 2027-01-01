/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.probe.mixin;

import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import weftfabric.testkit.agent.StableHash;

import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceKey;

/** Gives maps with holders as keys (effects and attributes of an entity, points of interest) the same order in every run. */
@Mixin(Holder.Reference.class)
abstract class HolderReferenceMixin implements StableHash {
	@Shadow
	@Nullable
	private ResourceKey<?> key;
	@Unique
	private int weft$hash;

	@Override
	public int hashCode() {
		if (weft$hash == 0) { // the key may come after the first use, then the first answer stays
			weft$hash = key == null ? System.identityHashCode(this) : key.hashCode();
		}

		return weft$hash;
	}
}
