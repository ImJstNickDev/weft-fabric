/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.areas;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Supplier;

import com.mojang.logging.LogUtils;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import weftfabric.launch.Features;
import weftfabric.runtime.mixin.areas.LevelDebugAccessor;

import net.minecraft.server.level.ServerLevel;

import net.fabricmc.loader.api.FabricLoader;

/**
 * Asked before each fork. Some things write into one place for the whole server while they are switched on: loggers and trackers
 * of Carpet, debug screens, somebody who peeks into an inventory. They are rare and made for an admin who looks at something, so
 * they stay as they are, and meanwhile everything has one thread.
 */
final class QuietCheck {
	/** Something that can be switched on and off. The answer says what is on, or is null. */
	interface Watch extends Supplier<@Nullable String> { }

	private static final Logger LOGGER = LogUtils.getLogger();

	/** Found when the server starts, because it reads all jars. */
	private static @Nullable String unknownMods;
	/** Made before the first fork, when all mods are ready. */
	private static @Nullable QuietCheck instance;

	/** Holds until the server stops. */
	private final @Nullable String always;
	private final Watch[] watches;
	private @Nullable String lastReason;

	QuietCheck(@Nullable String always, List<Watch> watches) {
		this.always = always;
		this.watches = watches.toArray(Watch[]::new);
		if (always != null) LOGGER.warn("[weft-fabric] One thread for all areas until the next start: {}", always);
	}

	static void start() {
		instance = null;

		try {
			unknownMods = KnownMods.findUnknown();
		} catch (IOException | UncheckedIOException e) {
			LOGGER.error("[weft-fabric] A mod cannot be read", e);
			unknownMods = "a mod cannot be read, see the error above";
		}
	}

	/** Only on the server thread and at rest. */
	static boolean isQuiet(ServerLevel level) {
		if (instance == null) instance = make();
		return instance.ask(((LevelDebugAccessor) level.debugSynchronizers()).weft$isSleeping());
	}

	private static QuietCheck make() {
		List<Watch> watches = new ArrayList<>();

		try {
			String verified = verified(Features.all());
			ModWatches.addTo(watches, FabricLoader.getInstance()::isModLoaded);
			return new QuietCheck(unknownMods != null ? unknownMods : verified, watches);
		} catch (Exception | LinkageError e) {
			LOGGER.error("[weft-fabric] A mod is not as it was when somebody read it", e);
			return new QuietCheck("nobody can ask the mods whether they are quiet, see the error above", List.of());
		}
	}

	/** The comparisons of a feature count in one place and keep what they saw last. */
	private static @Nullable String verified(Map<String, Features.State> features) {
		return features.entrySet().stream().filter(feature -> feature.getValue() == Features.State.VERIFY && !feature.getKey().equals(Areas.FEATURE))
				.map(feature -> "the feature " + feature.getKey() + " is compared with the original").sorted().findFirst().orElse(null);
	}

	/** @param isUnwatched whether nobody looks at the level with a debug screen */
	boolean ask(boolean isUnwatched) {
		if (always != null) return false;

		String reason = isUnwatched ? null : "somebody has a debug screen open";

		try {
			for (int i = 0; i < watches.length && reason == null; i++) reason = watches[i].get();
		} catch (RuntimeException e) {
			reason = "a mod does not say whether it is quiet: " + e;
		}

		if (!Objects.equals(reason, lastReason)) {
			lastReason = reason;
			LOGGER.info("[weft-fabric] {}", reason == null ? "The areas may run side by side again" : "One thread for all areas for now: " + reason);
		}

		return reason == null;
	}
}
