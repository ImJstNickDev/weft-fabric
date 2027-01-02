/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.idle;

import org.jetbrains.annotations.Nullable;
import weftfabric.launch.Features;
import weftfabric.runtime.Verify;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Interaction;
import net.minecraft.world.entity.Marker;
import net.minecraft.world.level.storage.TagValueOutput;

/**
 * Markers and interactions do nothing in their turn, but data packs place thousands of them. Only what the game does around the turn is
 * left: a data pack can ask for the number of ticks ({@code periodic_tick}), so they are counted as always.
 */
public final class IdleEntities {
	private static final String FEATURE = "idle-entities";
	private static final boolean ON = Features.isOn(FEATURE);
	private static final @Nullable Verify VERIFY = Features.isVerified(FEATURE) ? Verify.of(FEATURE) : null;

	private IdleEntities() { }

	/** Whether the turn of this entity does nothing. Somebody who sits on it gets his own turn inside of it. */
	public static boolean isIdle(Entity entity) {
		return ON && (entity.getClass() == Marker.class || entity.getClass() == Interaction.class) && !entity.isVehicle();
	}

	public static void tick(Entity entity, Runnable original) {
		if (VERIFY != null) {
			verify(entity, original);
			return;
		}

		entity.setOldPosAndRot();
		entity.tickCount++;
	}

	private static void verify(Entity entity, Runnable original) {
		int ticks = entity.tickCount;
		CompoundTag before = save(entity);
		original.run();
		VERIFY.compare(true, entity.tickCount == ticks + 1 && !entity.isRemoved() && entity.xo == entity.getX() && entity.yRotO == entity.getYRot()
				&& before.equals(save(entity)), () -> entity + " has changed in its turn");
	}

	private static CompoundTag save(Entity entity) {
		TagValueOutput output = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, entity.registryAccess());
		entity.saveWithoutId(output);
		return output.buildResult();
	}
}
