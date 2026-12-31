/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.entityindex;

import java.util.Iterator;
import java.util.List;
import java.util.Map;

import it.unimi.dsi.fastutil.ints.Int2ObjectLinkedOpenHashMap;
import it.unimi.dsi.fastutil.objects.Reference2ObjectOpenHashMap;
import net.minecraft.util.AbortableIterationConsumer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.entity.EntityAccess;
import net.minecraft.world.level.entity.EntityTypeTest;
import org.jetbrains.annotations.Nullable;

import weftfabric.launch.Features;
import weftfabric.runtime.Verify;

/**
 * The entities of one level by type. Every type keeps the order of the table of all entities, because that order decides
 * which entity a command finds first.
 */
public final class EntitiesByType<T extends EntityAccess> {
	private static final String FEATURE = "entity-index";
	private static final boolean ON = Features.isOn(FEATURE);
	private static final @Nullable Verify VERIFY = Features.isVerified(FEATURE) ? Verify.of(FEATURE) : null;

	private final Map<EntityType<?>, Int2ObjectLinkedOpenHashMap<T>> types = new Reference2ObjectOpenHashMap<>();
	/** Set when an entity id was used twice: the order can then differ, so everything goes through the original. */
	private boolean unreliable = !ON;

	/** @param replaced what the table of all entities held for this id */
	public void added(T entity, @Nullable Object replaced) {
		if (unreliable) return;

		if (replaced != null || !(entity instanceof Entity known)) {
			unreliable = true;
			types.clear();
			return;
		}

		types.computeIfAbsent(known.getType(), type -> new Int2ObjectLinkedOpenHashMap<>()).put(entity.getId(), entity);
	}

	/** @param removed what the table of all entities held for this id */
	public void removed(@Nullable Object removed) {
		if (unreliable || !(removed instanceof Entity known)) return;

		types.get(known.getType()).remove(known.getId());
	}

	/** Null if every entity has to be looked at. */
	private @Nullable Iterable<T> find(EntityTypeTest<T, ?> test) {
		if (unreliable || test.getClass() != EntityType.class) return null;

		Int2ObjectLinkedOpenHashMap<T> found = types.get((EntityType<?>) (Object) test);
		return found == null ? List.of() : found.values();
	}

	@SuppressWarnings("unchecked")
	public <U extends T> void visit(EntityTypeTest<T, U> test, AbortableIterationConsumer<U> visitor, Original<T> original) {
		Iterable<T> found = find(test);

		if (found == null) {
			original.visit(test, visitor);
		} else if (VERIFY == null) {
			for (T entity : found) {
				if (visitor.accept((U) entity).shouldAbort()) return;
			}
		} else {
			VERIFY.countComparison();
			Iterator<T> ours = found.iterator();
			boolean[] aborted = new boolean[1];
			original.visit(test, (U entity) -> {
				if (!ours.hasNext() || ours.next() != entity) VERIFY.report(() -> "unexpected " + entity);

				AbortableIterationConsumer.Continuation answer = visitor.accept(entity);
				aborted[0] = answer.shouldAbort();
				return answer;
			});
			if (!aborted[0] && ours.hasNext()) VERIFY.report(() -> "one too many of " + test);
		}
	}

	@FunctionalInterface
	public interface Original<T extends EntityAccess> {
		<U extends T> void visit(EntityTypeTest<T, U> test, AbortableIterationConsumer<U> visitor);
	}
}
