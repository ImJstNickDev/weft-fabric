/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.fleeblock;

import java.util.List;
import java.util.function.Supplier;

import org.jetbrains.annotations.Nullable;
import weftfabric.launch.Features;
import weftfabric.runtime.Verify;
import weftfabric.runtime.mixin.fleeblock.PendingBlockEntitiesAccessor;

import net.minecraft.core.SectionPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;

/**
 * Better Archeology lets some monsters flee from a fossil. Each of them copies the positions of all block entities in its
 * chunk and looks up every one again. Whether there is a fossil at all can be seen without that.
 */
public final class FleeBlocks {
	private static final String FEATURE = "flee-block";
	private static final boolean ON = Features.isOn(FEATURE);
	private static final @Nullable Verify VERIFY = Features.isVerified(FEATURE) ? Verify.of(FEATURE) : null;

	private FleeBlocks() { }

	public static List<BlockEntity> inRange(Entity mob, Class<?> wanted, Supplier<List<BlockEntity>> original) {
		if (!ON || mayHave(mob.level().getChunk(SectionPos.blockToSectionCoord(mob.getX()), SectionPos.blockToSectionCoord(mob.getZ())), wanted)) return original.get();
		if (VERIFY == null) return List.of();

		List<BlockEntity> expected = original.get();
		VERIFY.compare(expected.isEmpty(), true, () -> mob + " flees from " + expected);
		return expected;
	}

	/** Looking up a block entity that is not made yet makes it, and one that was removed is forgotten. Both must still happen. */
	private static boolean mayHave(LevelChunk chunk, Class<?> wanted) {
		if (!((PendingBlockEntitiesAccessor) chunk).weft$pendingBlockEntities().isEmpty()) return true;

		for (BlockEntity blockEntity : chunk.getBlockEntities().values()) {
			if (blockEntity.getClass() == wanted || blockEntity.isRemoved()) return true;
		}

		return false;
	}
}
