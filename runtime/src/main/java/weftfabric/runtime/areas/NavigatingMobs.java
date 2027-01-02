/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.areas;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.function.Function;

import com.google.common.collect.Iterators;
import it.unimi.dsi.fastutil.objects.ObjectIterator;
import it.unimi.dsi.fastutil.objects.ObjectIterators;
import it.unimi.dsi.fastutil.objects.ObjectSpliterator;
import it.unimi.dsi.fastutil.objects.ObjectSpliterators;
import it.unimi.dsi.fastutil.objects.ReferenceOpenHashSet;
import weftfabric.runtime.mixin.areas.TablesPathAccessor;

import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.navigation.PathNavigation;

/**
 * The mobs of a level that may have to look for another path when a block changes: {@code ServerLevel.navigatingMobs}, and the
 * shorter list of those that have a path, {@code LithiumData.Data.activeNavigations}. All areas change them at once. A turn that
 * changes a block only asks mobs of its own area, because the others are on their way at the same moment.
 *
 * <p>The order says nothing: vanilla has none either, and each mob finds its path for itself.
 *
 * @param <T> {@code Mob} or {@code PathNavigation}
 */
public final class NavigatingMobs<T> extends ReferenceOpenHashSet<T> {
	private final Set<T> all = ConcurrentHashMap.newKeySet();
	private final Function<T, Mob> mob;

	NavigatingMobs(Set<T> mobs, Function<T, Mob> mob) {
		super(0);
		this.mob = mob;
		all.addAll(mobs);
	}

	/** What the game gets instead of its table. */
	public static Set<Mob> ofMobs(Set<Mob> mobs) {
		return Areas.FORM == null ? mobs : new NavigatingMobs<>(mobs, mob -> mob);
	}

	/** What Lithium gets instead of its table. */
	public static ReferenceOpenHashSet<PathNavigation> ofPaths(ReferenceOpenHashSet<PathNavigation> paths) {
		return Areas.FORM == null ? paths : new NavigatingMobs<>(paths, path -> ((TablesPathAccessor) path).weft$mob());
	}

	@Override
	public ObjectIterator<T> iterator() {
		Here here = Here.get();
		if (here == null || here.isAtRest()) return ObjectIterators.asObjectIterator(all.iterator());

		return ObjectIterators.asObjectIterator(Iterators.filter(all.iterator(), one -> isOwn(here, mob.apply(one))));
	}

	private static boolean isOwn(Here here, Mob mob) {
		return !here.isOutside(mob.level(), mob.chunkPosition().x, mob.chunkPosition().z);
	}

	@Override
	public ObjectSpliterator<T> spliterator() {
		return ObjectSpliterators.asSpliteratorUnknownSize(iterator(), ObjectSpliterators.SET_SPLITERATOR_CHARACTERISTICS);
	}

	@Override
	public void forEach(Consumer<? super T> action) {
		iterator().forEachRemaining(action);
	}

	@Override
	public boolean add(T one) {
		return all.add(one);
	}

	/** Lithium also takes out what a mob does not have. */
	@Override
	public boolean remove(Object one) {
		return one != null && all.remove(one);
	}

	@Override
	public boolean contains(Object one) {
		return one != null && all.contains(one);
	}

	@Override
	public void clear() {
		all.clear();
	}

	@Override
	public int size() {
		return all.size();
	}

	@Override
	public boolean isEmpty() {
		return all.isEmpty();
	}
}
