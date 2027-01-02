/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.areas;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

import org.jetbrains.annotations.Nullable;
import weftfabric.launch.Features;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;

import net.fabricmc.loader.api.FabricLoader;

/**
 * Counts for the report about the areas. If they are only watched, it is about what the engine would meet on this server: how
 * the time is spread over the areas, which turns would have to be alone, and what leaves an area in the middle of a turn. If
 * they run side by side, it is about what they did, see {@link RunCounts}. It runs on the server thread, except for {@link AreaFile}.
 */
public final class AreaCount {
	static final String FEATURE = "areas";
	public static final boolean ON = Features.isOn(FEATURE);

	/** To measure a tick makes it slower, so that is done rarely. 37 is a prime: whatever happens every 2, 5 or 20 ticks gets its share. */
	private static final int TICKS_PER_SAMPLE = 37;
	private static final long PERIOD = TimeUnit.MINUTES.toNanos(1);

	private static final AreaFile FILE = new AreaFile(FabricLoader.getInstance().getGameDir().resolve("weft-fabric").resolve("areas.txt"));
	private static Counts counts = new Counts();
	private static long periodStart = System.nanoTime();
	private static long tickStart;
	/** Only while a measured tick runs. */
	private static @Nullable Sample sample;

	private AreaCount() { }

	public static void startTick(int number) {
		CountedTurn.forget();
		tickStart = System.nanoTime();
		if (number % TICKS_PER_SAMPLE == 0) sample = new Sample(counts);
	}

	public static void endTick(MinecraftServer server) {
		long now = System.nanoTime();
		counts.ticks++;

		if (sample != null) {
			sample.endTick(now - tickStart);
			sample = null;

			for (ServerLevel level : server.getAllLevels()) LevelAreas.of(level).countLand();
		}

		if (now - periodStart >= PERIOD) endPeriod();
	}

	private static void endPeriod() {
		FILE.add(counts);
		counts = new Counts();
		periodStart = System.nanoTime();
	}

	/** The server stops. */
	public static void stop() {
		endPeriod();
		FILE.close();
	}

	/** What {@code /weft areas} shows. */
	public static List<String> lastReport() {
		if (!ON) return List.of("The feature " + FEATURE + " is off.");
		if (Areas.FORM == null) return FILE.lastReport();

		List<String> lines = new ArrayList<>(RunReport.state());
		lines.add("");
		lines.addAll(FILE.lastReport());
		return lines;
	}

	/** What {@code /weft areas places} shows. */
	public static List<String> dearestPlaces(MinecraftServer server) {
		if (Areas.FORM == null) return List.of("Areas do not run side by side.");

		List<String> lines = new ArrayList<>();
		for (ServerLevel level : server.getAllLevels()) lines.addAll(LevelAreas.of(level).describePlaces());
		return lines.isEmpty() ? List.of("No dimension has more than one area.") : lines;
	}

	static Counts counts() {
		return counts;
	}

	static @Nullable Sample sample() {
		return sample;
	}
}
