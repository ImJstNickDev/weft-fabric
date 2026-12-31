/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime;

import java.io.FileDescriptor;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.ConcurrentSkipListMap;
import java.util.concurrent.atomic.LongAdder;
import java.util.function.Supplier;
import java.util.stream.Collectors;

import com.mojang.logging.LogUtils;
import org.slf4j.Logger;

/** Counts how often a feature in verify mode was compared with the original code, and reports every difference. */
public final class Verify {
	private static final Logger LOGGER = LogUtils.getLogger();
	private static final int SHOWN = 20;
	private static final Map<String, Verify> ALL = new ConcurrentSkipListMap<>();

	static {
		Runtime.getRuntime().addShutdownHook(new Thread(Verify::printSummary, "weft-fabric verify"));
	}

	private final String feature;
	private final LongAdder compared = new LongAdder();
	private final LongAdder different = new LongAdder();

	/** The log is already closed when the JVM ends, and System.out leads to it. Written at once, because others end at the same time. */
	private static void printSummary() {
		String lines = ALL.values().stream().map(verify -> verify + "\n").collect(Collectors.joining());

		try {
			new FileOutputStream(FileDescriptor.out).write(lines.getBytes(StandardCharsets.UTF_8));
		} catch (IOException e) {
			LOGGER.error("[weft-fabric verify] no summary", e);
		}
	}

	private Verify(String feature) {
		this.feature = feature;
	}

	public static Verify of(String feature) {
		return ALL.computeIfAbsent(feature, Verify::new);
	}

	/** Returns {@code original}, whatever {@code ours} says. */
	public boolean compare(boolean original, boolean ours, Supplier<String> context) {
		compared.increment();
		if (original != ours) report(() -> "expected " + original + ", got " + ours + ": " + context.get());

		return original;
	}

	/** For features where only a wrong result is visible. */
	public void report(Supplier<String> context) {
		different.increment();
		if (different.sum() <= SHOWN) LOGGER.error("[weft-fabric verify] {}: {}", feature, context.get());
	}

	public void countComparison() {
		compared.increment();
	}

	@Override
	public String toString() {
		return "[weft-fabric verify] " + feature + ": " + compared + " compared, " + different + " different";
	}
}
