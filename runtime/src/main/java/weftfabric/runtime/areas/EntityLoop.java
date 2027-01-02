/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.areas;

import java.util.function.Consumer;

import org.jetbrains.annotations.Nullable;

import net.minecraft.world.entity.Entity;

/** The loop over the entities of a level. */
record EntityLoop(LevelAreas areas, Land land, Consumer<Entity> turn, long draw) implements Fork.Loop<Entity> {
	@Override
	public @Nullable Area areaOf(Entity entity) {
		Cell cell = land.cellOf(entity);
		return cell == null ? null : cell.area;
	}

	@Override
	public long nanosOf(Area area) {
		return area.entityNanos;
	}

	@Override
	public void setNanosOf(Area area, long nanos) {
		area.entityNanos = nanos;
	}

	@Override
	public boolean isUnknown(Entity entity) {
		return EntityKind.of(entity) == EntityKind.UNKNOWN;
	}

	@Override
	public Fork.When ask(Entity entity, Area area) {
		Reason reason = areas.whyAlone(entity, area);
		if (reason == null) return Fork.When.BESIDE;

		Here.get().tally.addAlone(reason); // the fork asks again only after BESIDE
		return reason.when;
	}

	@Override
	public void turn(Entity entity) {
		Here here = Here.get();
		if (here != null) here.startTurn(entity, Luck.seedOf(draw, entity.getId()));

		turn.accept(entity);
	}
}
