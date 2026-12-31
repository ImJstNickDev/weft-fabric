/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.nbttags;

import java.util.function.BooleanSupplier;

import org.jetbrains.annotations.Nullable;
import weftfabric.launch.Features;
import weftfabric.runtime.Verify;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;

/** An NBT pattern that can be answered from the entity itself, always or most of the time. Vanilla saves the whole entity to compare it. */
public interface KnownPattern {
	String FEATURE = "nbt-tags";
	boolean ON = Features.isOn(FEATURE);
	@Nullable Verify VERIFY = Features.isVerified(FEATURE) ? Verify.of(FEATURE) : null;

	/** Null if the entity has to be saved each time. */
	static @Nullable KnownPattern of(CompoundTag pattern) {
		if (!ON) return null;

		KnownPattern tags = TagsPattern.of(pattern);
		return tags == null ? ItemPattern.of(pattern) : tags;
	}

	/** Asks {@code original} only when needed. */
	boolean matches(Entity entity, BooleanSupplier original);
}
