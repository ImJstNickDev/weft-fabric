/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.areas;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;

import com.mojang.logging.LogUtils;
import org.slf4j.Logger;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;

/**
 * Saves players, chunks, entities, points of interest and all other data of the world at one moment, so that an item that went
 * from one to the other is there exactly once. One thing that cannot be saved does not keep the rest from it.
 */
public final class WorldSave {
	private static final Logger LOGGER = LogUtils.getLogger();

	private WorldSave() { }

	/** On the server thread and between two ticks. Returns what did not work, as far as anybody has noticed it. */
	static List<String> run(MinecraftServer server) {
		List<String> problems = new ArrayList<>();

		try (LoggedProblems logged = LoggedProblems.listen()) {
			if (!isDone("The save of everything", () -> server.saveEverything(false, true, true), problems)) {
				isDone("The save of the players", () -> server.getPlayerList().saveAll(), problems);

				for (ServerLevel level : server.getAllLevels()) {
					isDone("The save of " + level.dimension().location(), () -> level.save(null, true, false), problems);
				}
			}

			problems.addAll(logged.texts());
		}

		return problems;
	}

	private static boolean isDone(String what, Runnable work, List<String> problems) {
		try {
			work.run();
			return true;
		} catch (Throwable e) {
			LOGGER.error("[weft-fabric] {} was broken off", what, e);
			problems.add(what + " was broken off: " + e);
			return false;
		}
	}

	/**
	 * An entity that cannot be saved breaks off the save of its level, and nothing that comes after it is saved. After a fault
	 * that must not happen, so the entity is left out. In vanilla it ends the server each time.
	 */
	public static boolean save(Entity entity, BooleanSupplier original) {
		if (!Guard.mayBeDamaged()) return original.getAsBoolean();

		try {
			return original.getAsBoolean();
		} catch (RuntimeException | Error e) {
			LOGGER.error("[weft-fabric] {} at {} cannot be saved, so it is lost", EntityType.getKey(entity.getType()), entity.blockPosition().toShortString(), e);
			return false;
		}
	}
}
