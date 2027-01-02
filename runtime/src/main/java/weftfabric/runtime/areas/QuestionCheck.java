/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.areas;

import org.jetbrains.annotations.Nullable;
import weftfabric.launch.Features;
import weftfabric.runtime.Verify;
import weftfabric.runtime.mixin.areas.LegacyRandomSourceAccessor;

import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;

/**
 * Verify mode: a question must not change the game. So it may not draw a random number, neither one of the level nor one of
 * the entity, and it may not ask the level for a chunk, which would load it or keep it from being unloaded.
 */
final class QuestionCheck {
	private static final @Nullable Verify VERIFY = Features.isVerified(AreaCount.FEATURE) ? Verify.of(AreaCount.FEATURE) : null;
	static final boolean ON = VERIFY != null;

	private static boolean isAsking;

	private QuestionCheck() { }

	static @Nullable Reason ask(Questions questions, Entity entity, Area own) {
		VERIFY.countComparison();
		long ofLevel = numbers(entity.level().random), ofEntity = numbers(entity.getRandom());
		isAsking = true;
		Reason reason = questions.whyAlone(entity, own);
		isAsking = false;
		if (numbers(entity.level().random) != ofLevel || numbers(entity.getRandom()) != ofEntity) VERIFY.report(() -> "a question about " + entity.getType() + " drew a random number");

		return reason;
	}

	/** Somebody asks for a chunk. */
	static void noteChunk() {
		if (isAsking) VERIFY.report(() -> "a question asked for a chunk");
	}

	/** Changes with every random number that is drawn. */
	private static long numbers(RandomSource random) {
		return random instanceof LegacyRandomSourceAccessor source ? source.weft$seed().get() : 0;
	}
}
