/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.ingame;

import java.util.function.Supplier;

import com.mojang.logging.LogUtils;
import org.slf4j.Logger;
import weftfabric.testkit.ingame.visible.VisibleTest;

import net.minecraft.server.MinecraftServer;

import net.fabricmc.api.DedicatedServerModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;

/** Runs all tests in one tick, as soon as their chunks are loaded. The command "ingame" reads the log. */
public final class InGame implements DedicatedServerModInitializer {
	private static final Logger LOGGER = LogUtils.getLogger();
	private static final int STEPS = Integer.getInteger("weftfabric.testkit.ingame", 0);
	private static final long SEED = Long.getLong("weftfabric.testkit.seed", 1);

	private VisibleTest visible;

	@Override
	public void onInitializeServer() {
		if (STEPS == 0) return;
		ServerLifecycleEvents.SERVER_STARTED.register(server -> visible = new VisibleTest(server));
		ServerTickEvents.END_SERVER_TICK.register(this::tick);
	}

	private void tick(MinecraftServer server) {
		if (visible == null || !visible.isReady()) return;
		VisibleTest test = visible;
		visible = null;
		run("ticking-chunks", () -> new TickingChunksTest(server.overworld()).run());
		run("watched-entities", () -> test.run(SEED, STEPS));
		LOGGER.info("[ingame] finished");
	}

	private static void run(String name, Supplier<String> test) {
		try {
			LOGGER.info("[ingame] {}: passed, {}", name, test.get());
		} catch (RuntimeException | AssertionError e) {
			LOGGER.error("[ingame] {}: FAILED, {}", name, e.getMessage(), e);
		}
	}
}
