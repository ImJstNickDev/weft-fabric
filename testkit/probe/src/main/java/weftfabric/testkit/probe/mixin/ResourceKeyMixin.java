/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.probe.mixin;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import weftfabric.testkit.agent.StableHash;

import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;

/** Gives maps with registry keys (recipe books, recipes used in a furnace) the same order in every run. */
@Mixin(ResourceKey.class)
abstract class ResourceKeyMixin implements StableHash {
	@Shadow
	@Final
	private ResourceLocation registryName;
	@Shadow
	@Final
	private ResourceLocation location;

	@Override
	public int hashCode() {
		return registryName.hashCode() * 31 + location.hashCode();
	}
}
