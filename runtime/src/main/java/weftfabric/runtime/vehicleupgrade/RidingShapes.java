/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.vehicleupgrade;

import java.util.Optional;
import java.util.function.Supplier;

import org.jetbrains.annotations.Nullable;
import weftfabric.launch.Features;
import weftfabric.runtime.Verify;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.EntityCollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Vehicle Upgrade lets animals with a rider walk through leaves. To find out whether it has to, it looks up its settings
 * every time anything asks for the shape of a block. Whether somebody rides is much easier to see.
 */
public final class RidingShapes {
	private static final String FEATURE = "vehicle-upgrade";
	private static final boolean ON = Features.isOn(FEATURE);
	private static final @Nullable Verify VERIFY = Features.isVerified(FEATURE) ? Verify.of(FEATURE) : null;

	private RidingShapes() { }

	public static Optional<VoxelShape> shape(CollisionContext context, Supplier<Optional<VoxelShape>> original) {
		if (!ON || context instanceof EntityCollisionContext of && of.getEntity() != null && isInvolved(of.getEntity())) return original.get();
		if (VERIFY == null) return Optional.empty();

		Optional<VoxelShape> expected = original.get();
		VERIFY.compare(expected.isEmpty(), true, () -> "another shape without anybody riding");
		return expected;
	}

	private static boolean isInvolved(Entity entity) {
		return entity.isPassenger() || entity.hasControllingPassenger();
	}
}
