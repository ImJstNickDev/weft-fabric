/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.progress;

import net.minecraft.advancements.AdvancementProgress;
import net.minecraft.advancements.AdvancementRequirements;
import net.minecraft.advancements.CriterionProgress;

/** Never executed, see docs/architecture.md. */
final class Skipped {
	private Skipped() { }

	static void methods(AdvancementProgress progress, AdvancementRequirements requirements, CriterionProgress criterion) {
		progress.isDone();
		progress.getCriterion("");
		requirements.test(name -> true);
		criterion.isDone();
	}
}
