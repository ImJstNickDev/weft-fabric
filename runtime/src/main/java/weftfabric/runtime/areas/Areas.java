/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.areas;

import java.util.List;
import java.util.Locale;

import com.mojang.logging.LogUtils;
import org.jetbrains.annotations.Nullable;
import weftfabric.launch.Features;
import weftfabric.launch.LaunchHooks;

import net.fabricmc.loader.api.FabricLoader;

/** The switch of the feature {@code areas}, and what the command line says about it. See docs/threads.md. */
public final class Areas {
	static final String FEATURE = "areas";
	public static final boolean ON = Features.isOn(FEATURE);
	/** Null if the areas are only watched: then every loop runs as in vanilla. */
	static final @Nullable AreaForm FORM = ON ? form(System.getProperty("weftfabric.areas.form", "count")) : null;

	private static final List<String> LOOPS = List.of(System.getProperty("weftfabric.areas.loops", "entities,spawning,growth").split(","));
	/** What areas do side by side. The other loops stay as in vanilla. */
	static final boolean SHARES_ENTITIES = LOOPS.contains("entities"), SHARES_SPAWNING = LOOPS.contains("spawning"), SHARES_GROWTH = LOOPS.contains("growth");

	private Areas() { }

	/** The thread that runs the game calls this before the first tick. */
	public static void start() {
		if (FORM == null) return;

		Here.startGame();
		Guard.start(FabricLoader.getInstance().getConfigDir().resolve("weft-fabric").resolve("areas-stopped.txt"));
		QuietCheck.start();
		String refusal = LaunchHooks.get().checkWorldForAreas();

		if (refusal != null) {
			LogUtils.getLogger().warn(refusal);
			Guard.turnOff("nobody has agreed to it for this world yet. The log of the start says what to do");
		}

		if (!Guard.isStopped()) SafeStop.start();
	}

	/** {@code /weft areas off}. Returns the answer for whoever typed it. */
	public static String turnOff(String who) {
		if (FORM == null) return "Areas do not run side by side here.";

		String reason = Guard.reason();
		if (reason != null) return "One thread does everything already: " + reason + ".";

		Guard.turnOff(who + " has turned the areas off until the next start");
		return "From the next loop on one thread does everything. To let areas run side by side again, start the server again.";
	}

	static String describeForm() {
		String name = "form " + FORM.name().toLowerCase(Locale.ROOT);
		return FORM == AreaForm.THREADS ? name + " with up to " + AreaForm.MOST_THREADS + " threads" : name;
	}

	private static @Nullable AreaForm form(String name) {
		if (name.equals("count")) return null;

		for (AreaForm form : AreaForm.values()) {
			if (form.name().toLowerCase(Locale.ROOT).equals(name)) return form;
		}

		LogUtils.getLogger().warn("[weft-fabric] -Dweftfabric.areas.form={} is unknown, so the areas are only watched", name);
		return null;
	}
}
