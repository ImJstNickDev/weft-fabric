/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.areas;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import com.google.common.collect.Iterators;
import it.unimi.dsi.fastutil.ints.Int2ObjectLinkedOpenHashMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import org.jetbrains.annotations.Nullable;

import net.minecraft.util.AbortableIterationConsumer;
import net.minecraft.world.level.entity.EntityAccess;
import net.minecraft.world.level.entity.EntityLookup;
import net.minecraft.world.level.entity.EntityTypeTest;

/**
 * Takes the place of {@code PersistentEntitySectionManager.visibleEntityStorage}: all entities of a level that somebody can
 * find. In the middle of a round an area finds what it has added, and no longer what it has removed. The game is told when all
 * stand, through the same methods, so that whoever listens there hears it at rest and in the right order.
 *
 * @param <T> {@code Entity}
 */
public final class AllEntities<T extends EntityAccess> extends EntityLookup<T> {
	/** What one area has changed. */
	private static final class Own<T extends EntityAccess> extends OwnChanges<Int2ObjectMap<T>, T> {
		/** Null stands for one that is gone. */
		private final Map<UUID, T> byUuid = new HashMap<>();

		private Own(Object table) {
			super(table);
		}
	}

	AllEntities() { }

	/** What the game gets instead of its table. */
	public static <T extends EntityAccess> EntityLookup<T> of(EntityLookup<T> table) {
		return Areas.FORM == null ? table : new AllEntities<>();
	}

	private @Nullable Own<T> own() {
		return Notes.ownIn(this);
	}

	private Own<T> ownOrNew() {
		Own<T> own = own();
		return own == null ? new Own<>(this) : own;
	}

	/** If the UUID is known, vanilla only writes a warning. */
	@Override
	public void add(T entity) {
		Notes notes = Notes.ofTurn();

		if (notes == null) {
			super.add(entity);
		} else if (getEntity(entity.getUUID()) != null) {
			notes.add(() -> super.add(entity));
		} else {
			Own<T> own = ownOrNew();
			own.byUuid.put(entity.getUUID(), entity);
			own.change(entity.getId(), entity, all -> all.put(entity.getId(), entity));
			notes.add(() -> super.add(entity), own);
		}
	}

	@Override
	public void remove(T entity) {
		Notes notes = Notes.ofTurn();

		if (notes == null) {
			super.remove(entity);
			return;
		}

		Own<T> own = ownOrNew();
		own.byUuid.put(entity.getUUID(), null);
		own.change(entity.getId(), null, all -> all.remove(entity.getId()));
		notes.add(() -> super.remove(entity), own);
	}

	@Override
	public @Nullable T getEntity(int id) {
		Own<T> own = own();
		return own != null && own.knows(id) ? own.get(id) : super.getEntity(id);
	}

	@Override
	public @Nullable T getEntity(UUID uuid) {
		Own<T> own = own();
		return own != null && own.byUuid.containsKey(uuid) ? own.byUuid.get(uuid) : super.getEntity(uuid);
	}

	/** In a round this does not use the index of the feature {@code entity-index}, which knows nothing about the own changes. */
	@Override
	public <U extends T> void getEntities(EntityTypeTest<T, U> test, AbortableIterationConsumer<U> visitor) {
		if (Notes.ofTurn() == null) {
			super.getEntities(test, visitor);
			return;
		}

		for (T entity : getAllEntities()) {
			U wanted = test.tryCast(entity);
			if (wanted != null && visitor.accept(wanted).shouldAbort()) return;
		}
	}

	/** In the order in which they came, like vanilla. */
	@Override
	public Iterable<T> getAllEntities() {
		Own<T> own = own();
		if (own == null) return super.getAllEntities();

		Int2ObjectMap<T> all = own.whole(this::copy);
		return () -> Iterators.unmodifiableIterator(all.values().iterator());
	}

	private Int2ObjectMap<T> copy() {
		Int2ObjectMap<T> ret = new Int2ObjectLinkedOpenHashMap<>(super.count());
		for (T entity : super.getAllEntities()) ret.put(entity.getId(), entity);
		return ret;
	}

	@Override
	public int count() {
		Own<T> own = own();
		return own == null ? super.count() : own.whole(this::copy).size();
	}
}
