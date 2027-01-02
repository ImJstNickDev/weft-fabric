/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.areas;

import java.util.AbstractMap;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Maps of mods in which several areas look something up or change something. In each of them an area only has to do with what
 * is its own, so it is enough if no single step is disturbed. The declarations in {@code mixin.areas} name the fields.
 */
public final class ModTables {
	private ModTables() { }

	/** For a map without null that is read for every new entity or block entity. */
	public static <K, V> Map<K, V> concurrent(Map<K, V> original) {
		return new ConcurrentHashMap<>(original);
	}

	public static <T> Set<T> concurrent(Set<T> original) {
		Set<T> ret = ConcurrentHashMap.newKeySet();
		ret.addAll(original);
		return ret;
	}

	public static <K, V> Map<K, V> locked(Map<K, V> original) {
		return Collections.synchronizedMap(original);
	}

	public static <K, V> HashMap<K, V> locked(HashMap<K, V> original) {
		return new LockedHashMap<>(original);
	}

	public static <K, V> WeakHashMap<K, V> locked(WeakHashMap<K, V> original) {
		return new LockedWeakMap<>(original);
	}

	/** The texts of Server Messages. Somebody is written down, and the next step takes him out again. */
	public static <V> Map<String, V> messageContexts(Map<String, V> original) {
		return new ContextMap<>(original);
	}

	/** The mods that own these fields declare them as {@code HashMap}. They only walk over them at rest. */
	private static final class LockedHashMap<K, V> extends HashMap<K, V> {
		private LockedHashMap(Map<K, V> original) {
			super(original);
		}

		@Override
		public synchronized V get(Object key) {
			return super.get(key);
		}

		@Override
		public synchronized boolean containsKey(Object key) {
			return super.containsKey(key);
		}

		@Override
		public synchronized V put(K key, V value) {
			return super.put(key, value);
		}

		@Override
		public synchronized V remove(Object key) {
			return super.remove(key);
		}
	}

	/** Even a look into it removes what the garbage collector has found. */
	private static final class LockedWeakMap<K, V> extends WeakHashMap<K, V> {
		private LockedWeakMap(Map<K, V> original) {
			super(original);
		}

		@Override
		public synchronized V getOrDefault(Object key, V other) {
			return super.getOrDefault(key, other);
		}

		@Override
		public synchronized V put(K key, V value) {
			return super.put(key, value);
		}

		@Override
		public synchronized V remove(Object key) {
			return super.remove(key);
		}
	}

	/** One map for each area, and the original for everybody else. */
	private static final class ContextMap<V> extends AbstractMap<String, V> {
		private final Map<String, V> original;

		private ContextMap(Map<String, V> original) {
			this.original = original;
		}

		@SuppressWarnings("unchecked") // nobody else uses the map of the area
		private Map<String, V> mine() {
			Here here = Here.get();
			return here == null ? original : (Map<String, V>) (Map<?, ?>) here.mods.messageContexts;
		}

		@Override
		public boolean containsKey(Object key) {
			return mine().containsKey(key);
		}

		@Override
		public V put(String key, V value) {
			return mine().put(key, value);
		}

		@Override
		public V remove(Object key) {
			return mine().remove(key);
		}

		@Override
		public Set<Entry<String, V>> entrySet() {
			return mine().entrySet();
		}
	}
}
