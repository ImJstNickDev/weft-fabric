/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.governance;

import java.net.URL;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.LongAdder;

import weftfabric.launch.Features;

import net.fabricmc.loader.impl.util.log.Log;
import net.fabricmc.loader.impl.util.log.LogCategory;

/**
 * Remembers classes that do not exist. Some mods look for a class of another mod again and again to find out whether
 * that mod is there, and every time all jars had to be searched.
 */
final class MissingClasses {
	private static final String FEATURE = "missing-classes";
	/** Mixin makes classes in here when they are needed. */
	private static final String GENERATED = "org.spongepowered.asm.synthetic.";
	/** A class is only remembered when it was missing this often. */
	private static final int REPEATED = 3;
	private static final int MOST = 10_000;

	private final Map<String, Integer> misses = new ConcurrentHashMap<>();
	private final ClassLoader loader;
	private final boolean verify = Features.isVerified(FEATURE);
	private final LongAdder compared = new LongAdder();
	private final LongAdder different = new LongAdder();

	private MissingClasses(ClassLoader loader) {
		this.loader = loader;
		if (verify) Runtime.getRuntime().addShutdownHook(new Thread(() -> VerifySummary.print(FEATURE, compared.sum(), different.sum()), "weft-fabric missing-classes"));
	}

	/** Null if the feature is off. */
	static MissingClasses create(ClassLoader loader) {
		return Features.isOn(FEATURE) ? new MissingClasses(loader) : null;
	}

	boolean isKnown(String name) {
		Integer count = misses.get(name);
		if (count == null || count < REPEATED) return false;
		if (!verify) return true;

		compared.increment();
		URL found = loader.getResource(name.replace('.', '/').concat(".class"));

		if (found != null) {
			different.increment();
			Log.error(LogCategory.KNOT, "[weft-fabric verify] %s: %s is there after all", FEATURE, name);
		}

		return false;
	}

	void add(String name) {
		if (name.startsWith(GENERATED)) return;
		if (misses.size() >= MOST) misses.clear();

		misses.merge(name, 1, (count, one) -> Math.min(count + one, REPEATED));
	}

	void clear() {
		misses.clear();
	}
}
