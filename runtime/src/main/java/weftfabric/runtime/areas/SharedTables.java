/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.areas;

import java.util.Collections;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

import it.unimi.dsi.fastutil.objects.AbstractObject2ObjectMap;
import it.unimi.dsi.fastutil.objects.Object2ObjectMap;
import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.ObjectSet;
import org.jetbrains.annotations.Nullable;

/**
 * Tables that all areas use at once. Each access is one step that stands for itself, so the same content in a table that can be
 * used by several threads is enough.
 */
public final class SharedTables {
	private SharedTables() { }

	/**
	 * {@code PersistentEntitySectionManager.knownUuids}: an entity whose UUID is there already does not come. If two areas bring
	 * the same one in the same round, one of them wins, as in vanilla. {@code PlayerTeam.players}: the names of a team.
	 */
	public static <T> Set<T> set(Set<T> table) {
		return Areas.FORM == null ? table : sharedSet(table);
	}

	static <T> Set<T> sharedSet(Set<T> table) {
		Set<T> ret = ConcurrentHashMap.newKeySet();
		ret.addAll(table);
		return ret;
	}

	/**
	 * {@code SimpleCriterionTrigger.players}: every area looks up players of its own. {@code CommandStorage.namespaces}: what
	 * comes in is always the one object that the saved data have. {@code ObjectiveCriteria.CRITERIA_CACHE}: all statistics.
	 */
	public static <K, V> Map<K, V> map(Map<K, V> table) {
		return Areas.FORM == null ? table : new ConcurrentHashMap<>(table);
	}

	/**
	 * The same table with a lock around each access. {@code Scoreboard.playerScores} keeps its order, in which a command goes
	 * through the scores of all. {@code StatType.map} and the tables of {@code InfestedBlock} compare by identity.
	 */
	public static <K, V> Map<K, V> locked(Map<K, V> table) {
		return Areas.FORM == null ? table : Collections.synchronizedMap(table);
	}

	/** {@code FlowingFluid.shapes}: the shape of a fluid is worked out at the first question, which looks at the block above it. */
	public static <K, V> Map<K, V> shapes(Map<K, V> table) {
		return Areas.FORM == null ? table : new AskedOnce<>(table);
	}

	/** {@code ConcurrentHashMap} would hold a lock while it works something out. This one forgets the second of two answers. */
	static final class AskedOnce<K, V> extends ConcurrentHashMap<K, V> {
		AskedOnce(Map<K, V> table) {
			super(table);
		}

		@Override
		public V computeIfAbsent(K key, Function<? super K, ? extends V> ask) {
			V known = get(key);
			if (known != null) return known;

			V asked = ask.apply(key);
			V earlier = putIfAbsent(key, asked);
			return earlier == null ? asked : earlier;
		}
	}

	/** {@code Scoreboard.teamsByPlayer}: whoever looks at another mob asks for both teams. */
	public static <K, V> Object2ObjectMap<K, V> teams(Object2ObjectMap<K, V> table) {
		return Areas.FORM == null ? table : new Teams<>(table);
	}

	static final class Teams<K, V> extends AbstractObject2ObjectMap<K, V> {
		private final ConcurrentHashMap<K, V> table;

		Teams(Map<K, V> table) {
			this.table = new ConcurrentHashMap<>(table);
		}

		@Override
		public @Nullable V get(Object name) {
			return name == null ? null : table.get(name);
		}

		@Override
		public boolean containsKey(Object name) {
			return get(name) != null;
		}

		@Override
		public @Nullable V put(K name, V team) {
			return table.put(name, team);
		}

		@Override
		public @Nullable V remove(Object name) {
			return name == null ? null : table.remove(name);
		}

		@Override
		public int size() {
			return table.size();
		}

		/** A copy, which the game never asks for. */
		@Override
		public ObjectSet<Entry<K, V>> object2ObjectEntrySet() {
			return new Object2ObjectOpenHashMap<>(table).object2ObjectEntrySet();
		}
	}
}
