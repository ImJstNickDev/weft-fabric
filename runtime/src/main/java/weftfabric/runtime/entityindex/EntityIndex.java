/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.entityindex;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

import it.unimi.dsi.fastutil.longs.Long2ObjectAVLTreeMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectSortedMap;
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import it.unimi.dsi.fastutil.objects.Reference2ObjectOpenHashMap;
import org.jetbrains.annotations.Nullable;
import weftfabric.launch.Features;
import weftfabric.runtime.Verify;
import weftfabric.runtime.areas.Here;
import weftfabric.runtime.areas.Notes;

import net.minecraft.util.AbortableIterationConsumer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.entity.EntityAccess;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.phys.AABB;

/**
 * Keeps, for every question that is asked again and again, the entities of one level that are the answer.
 *
 * <p>Every answer has the order of the table of all entities, because that order decides which entity a command finds
 * first. The answers are updated when an entity appears, disappears or changes its scoreboard tags.
 */
public final class EntityIndex {
	private static final String FEATURE = "entity-index";
	public static final boolean ON = Features.isOn(FEATURE);
	public static final @Nullable Verify VERIFY = Features.isVerified(FEATURE) ? Verify.of(FEATURE) : null;
	/** A question gets its own answer when it is asked this often. */
	private static final int REPEATED = 3;
	private static final int MOST_ANSWERS = 1024, MOST_QUESTIONS = 4096;
	private static volatile int groupVersion;

	/** To look at this many entities is always cheaper than to search all entities around a place. */
	private static final int FEW = 16;

	/** A level and the parts of it that lead to its index. */
	public interface Searchable {
		/** True only if it is certain that no entity that is wanted touches the box. */
		boolean weft$hasNoneIn(EntityTypeTest<?, ?> wanted, AABB box);
	}

	/** The entities that fit, by their place in the table of all entities. */
	private record Answer(Wanted wanted, Long2ObjectSortedMap<Entity> entities) { }

	private final Map<Wanted, Answer> answers = new HashMap<>();
	private final Object2IntOpenHashMap<Wanted> questions = new Object2IntOpenHashMap<>();
	/** The answers an entity can be in, by its type. Filled when needed. */
	private final Map<EntityType<?>, List<Answer>> byType = new Reference2ObjectOpenHashMap<>();
	/** The answers that depend on a scoreboard tag. */
	private final Map<String, List<Answer>> byTag = new HashMap<>();
	private long nextPlace;
	private int seenGroupVersion;
	private @Nullable Thread owner;
	/** Set when the table of all entities can no longer be followed. Everything then goes through the original. */
	private boolean unreliable = !ON;

	/** After a reload another set of types can belong to an entity type tag. */
	public static void groupsChanged() {
		groupVersion++;
	}

	/** @param replaced what the table of all entities held for this id */
	public void added(EntityAccess access, @Nullable Object replaced) {
		if (unreliable) return;

		owner = Thread.currentThread();

		if (replaced != null || !(access instanceof Entity entity) || !(entity.getTags() instanceof ObservedTags tags) || tags.index != null) {
			// The same id twice, or a mod that keeps the tags somewhere else.
			unreliable = true;
			forgetAnswers();
			return;
		}

		tags.index = this;
		tags.place = nextPlace++;

		for (Answer answer : answersFor(entity.getType())) {
			if (answer.wanted.fitsTags(tags)) answer.entities.put(tags.place, entity);
		}
	}

	/** @param removed what the table of all entities held for this id */
	public void removed(@Nullable Object removed) {
		if (!(removed instanceof Entity entity) || !(entity.getTags() instanceof ObservedTags tags) || tags.index != this) return;

		tags.index = null;

		for (Answer answer : answersFor(entity.getType())) {
			answer.entities.remove(tags.place);
		}
	}

	/** In the middle of a round this waits until all areas stand, because the answers belong to the whole level. */
	void tagChanged(Entity entity, ObservedTags tags, String tag) {
		Notes.make(() -> follow(entity, tags, tag));
	}

	private void follow(Entity entity, ObservedTags tags, String tag) {
		if (tags.index != this) return; // it has left the level meanwhile

		for (Answer answer : byTag.getOrDefault(tag, List.of())) {
			if (!answer.wanted.fitsType(entity.getType())) continue;

			if (answer.wanted.fitsTags(tags)) {
				answer.entities.put(tags.place, entity);
			} else {
				answer.entities.remove(tags.place);
			}
		}
	}

	/** Null if every entity has to be looked at. */
	private @Nullable Answer find(EntityTypeTest<?, ?> test, Collection<? extends EntityAccess> all) {
		Here here = Here.get();
		boolean isBehind = here != null && !here.isAtRest(); // what has changed in this round is only noted
		if (unreliable || isBehind || Thread.currentThread() != owner) return null;

		if (seenGroupVersion != groupVersion) {
			seenGroupVersion = groupVersion;
			forgetAnswers();
		}

		Wanted wanted;

		if (test instanceof Wanted known) {
			wanted = known;
		} else if (test.getClass() == EntityType.class) {
			wanted = Wanted.ofType((EntityType<?>) test);
		} else {
			return null;
		}

		Answer answer = answers.get(wanted);
		if (answer != null) return answer;

		if (questions.size() >= MOST_QUESTIONS) questions.clear();
		if (questions.addTo(wanted, 1) + 1 < REPEATED) return null;
		if (answers.size() >= MOST_ANSWERS) forgetAnswers();

		return collect(wanted, all);
	}

	private Answer collect(Wanted wanted, Collection<? extends EntityAccess> all) {
		Answer answer = new Answer(wanted, new Long2ObjectAVLTreeMap<>());

		for (EntityAccess access : all) {
			Entity entity = (Entity) access;
			ObservedTags tags = (ObservedTags) entity.getTags();
			if (wanted.fitsType(entity.getType()) && wanted.fitsTags(tags)) answer.entities.put(tags.place, entity);
		}

		answers.put(wanted, answer);
		byType.clear();
		for (String tag : wanted.with()) byTag.computeIfAbsent(tag, name -> new ArrayList<>()).add(answer);
		for (String tag : wanted.without()) byTag.computeIfAbsent(tag, name -> new ArrayList<>()).add(answer);

		return answer;
	}

	private List<Answer> answersFor(EntityType<?> type) {
		return byType.computeIfAbsent(type, any -> answers.values().stream().filter(answer -> answer.wanted.fitsType(type)).toList());
	}

	private void forgetAnswers() {
		answers.clear();
		questions.clear();
		byType.clear();
		byTag.clear();
	}

	/** See {@link Searchable#weft$hasNoneIn}. */
	public boolean hasNoneIn(EntityTypeTest<?, ?> test, AABB box, Collection<? extends EntityAccess> all) {
		Answer answer = find(test, all);
		// A dragon has parts that are found in an area, although they are not in the table.
		if (answer == null || answer.entities.size() > FEW || answer.wanted.fitsType(EntityType.ENDER_DRAGON)) return false;

		for (Entity entity : answer.entities.values()) {
			if (entity.getBoundingBox().intersects(box)) return false;
		}

		return true;
	}

	/**
	 * Shows the entities that fit to {@code visitor}.
	 *
	 * @param all the table of all entities
	 */
	@SuppressWarnings("unchecked")
	public <T extends EntityAccess, U extends T> void visit(EntityTypeTest<T, U> test, AbortableIterationConsumer<U> visitor, Collection<T> all, Runnable original) {
		Answer answer = find(test, all);

		if (answer == null) {
			original.run();
		} else if (VERIFY == null) {
			for (Entity entity : answer.entities.values()) {
				if (visitor.accept((U) entity).shouldAbort()) return;
			}
		} else {
			VERIFY.countComparison();
			Iterator<Entity> ours = answer.entities.values().iterator();

			for (T entity : all) {
				if (test.tryCast(entity) != null && (!ours.hasNext() || ours.next() != entity)) VERIFY.report(() -> "missing " + entity + " for " + test);
			}

			if (ours.hasNext()) VERIFY.report(() -> "one too many for " + test);

			original.run();
		}
	}
}
