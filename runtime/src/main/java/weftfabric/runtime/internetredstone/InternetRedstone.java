/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.internetredstone;

import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;

import com.sun.net.httpserver.HttpExchange;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import weftfabric.launch.Features;

import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;

/**
 * Repairs the mod Internet Redstone. It reads and changes blocks on the thread of its web server, while the server
 * thread ticks the same world.
 */
public final class InternetRedstone {
	private static final Logger LOGGER = LoggerFactory.getLogger("weft-fabric");

	public static final boolean ON = Features.isOn("internet-redstone");
	private static final long LIMIT = TimeUnit.SECONDS.toNanos(Integer.getInteger("weftfabric.internet-redstone.seconds", 10));
	private static final boolean TRACE = Features.isOn("internet-redstone-trace");

	private static MinecraftServer server;

	private InternetRedstone() { }

	public static void start(MinecraftServer newServer) {
		server = newServer;
	}

	/** Handles a web request on the server thread. Called by the thread of the web server. */
	public static void handle(HttpExchange exchange, Runnable work) throws Throwable {
		if (HandOver.run(task -> server.schedule(server.wrapRunnable(task)), server::isStopped, LIMIT, work)) return;

		byte[] text = "The server is busy. Nothing was changed.".getBytes(StandardCharsets.UTF_8);
		exchange.sendResponseHeaders(503, text.length);
		exchange.getResponseBody().write(text);
		exchange.close();
	}

	public static void answer(Runnable answer) {
		HandOver.answer(answer);
	}

	/** Logs which thread changes a block, for the test kit. */
	public static void trace(BlockPos pos) {
		if (TRACE) LOGGER.info("Internet Redstone changes the block at {}", pos.toShortString(), new Throwable("on " + Thread.currentThread().getName()));
	}
}
