/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.areas;

import org.jetbrains.annotations.Nullable;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.entity.EntityTickList;

/**
 * Takes the place of {@code ServerLevel.entityTickList}: the entities that have turns, in the order of their turns. What an area
 * changes in the middle of a round is told to the game when all stand. Nobody misses it: in vanilla too an entity that comes
 * has its first turn in the next tick. The only question in the middle of a turn is whether a passenger has turns.
 */
public final class TickingEntities extends EntityTickList {
	TickingEntities() { }

	/** What the game gets instead of its table. */
	public static EntityTickList of(EntityTickList table) {
		return Areas.FORM == null ? table : new TickingEntities();
	}

	@Override
	public void add(Entity entity) {
		change(entity, true, () -> super.add(entity));
	}

	@Override
	public void remove(Entity entity) {
		change(entity, null, () -> super.remove(entity));
	}

	private void change(Entity entity, @Nullable Boolean hasTurns, Runnable change) {
		Notes notes = Notes.ofTurn();

		if (notes == null) {
			change.run();
			return;
		}

		OwnChanges<Object, Boolean> own = Notes.ownIn(this);
		if (own == null) own = new OwnChanges<>(this);
		own.change(entity.getId(), hasTurns, all -> { });
		notes.add(change, own);
	}

	@Override
	public boolean contains(Entity entity) {
		OwnChanges<Object, Boolean> own = Notes.ownIn(this);
		return own != null && own.knows(entity.getId()) ? own.get(entity.getId()) != null : super.contains(entity);
	}
}
