/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.ingame.visible;

import java.util.List;
import java.util.stream.Stream;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;

/** The features watched-entities and quiet-tracker: do players see what they would see without it? */
public final class VisibleTest {
	/** In chunks around the middle. Two more are needed so that everything in here runs. */
	private static final int LOADED = 18;
	private static final int PLAYERS = 5;

	private final MinecraftServer server;
	private final List<ServerLevel> ours;
	private final List<ServerLevel> original;

	public VisibleTest(MinecraftServer server) {
		this.server = server;
		ours = List.of(level("ours"), level("ours_other"));
		original = List.of(level("original"), level("original_other"));
		levels().forEach(level -> level.getChunkSource().addTicketWithRadius(TicketType.FORCED, new ChunkPos(0, 0), LOADED + 2));
		Errors.register();
	}

	private ServerLevel level(String name) {
		return server.getLevel(ResourceKey.create(Registries.DIMENSION, ResourceLocation.fromNamespaceAndPath("weft-testkit-ingame", name)));
	}

	private Stream<ServerLevel> levels() {
		return Stream.concat(ours.stream(), original.stream());
	}

	/** Nothing is loaded while the test runs, because both copies would have to wait for it in the same way. */
	public boolean isReady() {
		return levels().allMatch(level -> ChunkPos.rangeClosed(new ChunkPos(0, 0), LOADED).allMatch(level::areEntitiesActuallyLoadedAndTicking));
	}

	public String run(long seed, int steps) {
		original.forEach(level -> Scene.ORIGINAL.add(level.getChunkSource().chunkMap));
		int before = Scene.shortcuts();
		String ret = new Twins(seed, new Copy(server, "ours", ours, PLAYERS), new Copy(server, "original", original, PLAYERS)).run(steps);
		int shortcuts = Scene.shortcuts() - before;
		boolean isVerified = "verify".equals(System.getProperty("weftfabric.watched-entities")); // then the game asks everywhere
		if (!isVerified && shortcuts < steps / 10) throw new Twins.Difference("the shortcut was used only " + shortcuts + " times");
		if (Scene.leftOut() == 0 && !"verify".equals(System.getProperty("weftfabric.quiet-tracker"))) throw new Twins.Difference("no entity was quiet");
		if (Errors.count == 0) throw new Twins.Difference("no mod has had an error");
		return ret + ", " + shortcuts + " shortcuts, " + Scene.leftOut() + " looks left out, " + Errors.count / 2 + " errors in the middle";
	}
}
