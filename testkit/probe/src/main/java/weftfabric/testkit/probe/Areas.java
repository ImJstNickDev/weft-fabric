/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.probe;

import java.util.function.Consumer;

import it.unimi.dsi.fastutil.objects.ReferenceLinkedOpenHashSet;
import weftfabric.testkit.agent.Streams;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;

/**
 * Loads the areas of the scenario one chunk after the other. The order in which chunks arrive decides the order in which
 * entities and block entities tick later, and with several chunks at once that order depends on the speed of the disk.
 */
final class Areas {
	private static final TicketType LOADED = new TicketType(TicketType.NO_TIMEOUT, TicketType.FLAG_LOADING);
	private static final TicketType TICKING = new TicketType(TicketType.NO_TIMEOUT, TicketType.FLAG_LOADING | TicketType.FLAG_SIMULATION
			| TicketType.FLAG_KEEP_DIMENSION_ACTIVE);
	/** Radius of the ticket that lets the entities of one chunk tick: this many chunks around it are complete. */
	private static final int NEIGHBOURS = 2;
	private static final int FIRST_ENTITY_ID = 1_000_000;

	private Areas() {
	}

	/**
	 * What entities get when they are created must not depend on what happened at startup: their number, which decides who
	 * thinks in which tick, and their random numbers, which some use at once, for example for a countdown.
	 */
	static void prepare(MinecraftServer server, long seed) {
		Entity.ENTITY_COUNTER.set(FIRST_ENTITY_ID);
		Streams.restart(seed);

		for (ServerLevel level : server.getAllLevels()) {
			// the original set iterates in the order of the identity hashes, which differ in every JVM
			level.getChunkSource().chunkMap.getDistanceManager().chunksToUpdateFutures = new ReferenceLinkedOpenHashSet<>();
		}
	}

	static void load(MinecraftServer server, Scenario scenario) throws ReflectiveOperationException {
		// a player loads this far; afterwards players at the edge of an area change nothing any more
		int far = server.getPlayerList().getViewDistance() + 2;
		Scenario.Area start = scenario.areas.getFirst();
		level(server, start.dimension()).getChunk(start.from()[0], start.from()[1]);
		Quiet.findLightThreads();

		for (Scenario.Area area : scenario.areas) {
			ServerLevel level = level(server, area.dimension());
			int view = area.margin() == null ? far : area.margin();
			Consumer<ChunkPos> wait = pos -> {
				// the generator uses all cores if it gets everything at once
				if (!scenario.generate) {
					Quiet.await(server);
					level.entityManager.processPendingLoads();
				}
			};

			each(area, view + NEIGHBOURS, pos -> {
				level.getChunkSource().addTicketWithRadius(LOADED, pos, 0);
				wait.accept(pos);
			});
			Quiet.await(server);
			each(area, view, pos -> {
				level.getChunkSource().addTicketWithRadius(LOADED, pos, NEIGHBOURS);
				wait.accept(pos);
			});
			each(area, 0, pos -> {
				level.getChunkSource().addTicketWithRadius(TICKING, pos, NEIGHBOURS);
				wait.accept(pos);
			});
		}

		Quiet.await(server);
	}

	static ServerLevel level(MinecraftServer server, String dimension) {
		ServerLevel level = server.getLevel(ResourceKey.create(Registries.DIMENSION, ResourceLocation.parse(dimension)));

		if (level == null) {
			throw new IllegalStateException("there is no dimension " + dimension);
		}

		return level;
	}

	private static void each(Scenario.Area area, int margin, Consumer<ChunkPos> action) {
		for (int z = area.from()[1] - margin; z <= area.to()[1] + margin; z++) {
			for (int x = area.from()[0] - margin; x <= area.to()[0] + margin; x++) {
				action.accept(new ChunkPos(x, z));
			}
		}
	}
}
