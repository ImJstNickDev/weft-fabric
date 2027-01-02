/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.faults;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import org.jetbrains.annotations.Nullable;
import weftfabric.runtime.areas.EngineDoor;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

import net.fabricmc.loader.api.FabricLoader;

/**
 * Provokes the faults that {@code -Dweftkit.faults} names, one after the other, and writes down what the engine did about each.
 * After all but the last one the engine starts again, as if the owner had deleted its file and restarted the server.
 */
public final class Faults {
	private static final List<Fault> WANTED = Arrays.stream(System.getProperty("weftkit.faults", "").split(",")).filter(name -> !name.isEmpty()).map(Fault::valueOf).toList();
	/** The tick in which the first one comes. */
	private static final int START = Integer.getInteger("weftkit.faults.tick", 1);
	private static final Path OUTPUT = FabricLoader.getInstance().getGameDir().resolve("weftkit/faults.json");
	/** Entities with this tag act and suffer. Without one of them anybody does. */
	private static final String ACTOR = "weft_actor";

	private record Turn(int id, boolean hasArea) { }

	private static final JsonArray results = new JsonArray();
	/** The turns of entities in this tick. */
	private static final List<Turn> turns = Collections.synchronizedList(new ArrayList<>());
	private static final Set<Integer> actors = ConcurrentHashMap.newKeySet();
	private static final List<Entity> leftovers = Collections.synchronizedList(new ArrayList<>());
	private static final AtomicInteger missingChunks = new AtomicInteger(300);
	private static int tick, next;

	private enum Step { PROVOKE, LOOK, GO_ON }

	private static volatile Step step = Step.PROVOKE;
	private static volatile @Nullable Fault current;
	/** Who must have a turn in the loop with the fault, in the order of the level, and what came of the turn that provoked it. */
	private static volatile List<Integer> members = List.of();
	private static volatile @Nullable String outcome;

	private Faults() {
	}

	static void removeLater(Entity entity) {
		leftovers.add(entity);
	}

	static int nextMissingChunk() {
		return missingChunks.incrementAndGet();
	}

	public static void startTick() {
		tick++;
		turns.clear();
		if (tick == 1 && WANTED.contains(Fault.STUCK)) EngineDoor.shortenDeadline(10);
	}

	public static void startTurn(Entity entity) {
		if (!WANTED.isEmpty()) turns.add(new Turn(entity.getId(), EngineDoor.hasArea()));
	}

	/** Still in the turn of this entity. */
	public static void endTurn(ServerLevel level, Entity entity) {
		if (step != Step.PROVOKE || next >= WANTED.size() || tick < START || !EngineDoor.isInTurn()) return;

		Fault fault = WANTED.get(next);
		int wanted = fault == Fault.SAME_UUID || fault == Fault.WAITING_TURN && EngineDoor.isAreaThread() ? 2 : 1;
		BlockPos far = EngineDoor.foreignPlace(level);
		LivingEntity victim = victim(level);
		if (far == null || victim == null || !canAct(level, entity, wanted)) return;

		if (current == null) {
			current = fault;
			// the others stand where nothing ticks
			members = EngineDoor.members().stream().map(Entity.class::cast).filter(member -> level.isPositionEntityTicking(member.blockPosition())).map(Entity::getId).toList();
		}

		try {
			fault.action.run(new Fault.Scene(level, entity, far, victim));
			outcome = EngineDoor.isInTurn() ? "the turn went on" : "the turn lost its area";
		} catch (RuntimeException | Error e) {
			outcome = "the turn broke off: " + e;
		}
	}

	/** One of each area, if the fault needs several. */
	private static synchronized boolean canAct(ServerLevel level, Entity entity, int wanted) {
		if (actors.size() >= wanted || hasActors(level) && !entity.getTags().contains(ACTOR)) return false;
		if (actors.stream().anyMatch(id -> !EngineDoor.isForeign(level.getEntity(id)))) return false;
		return actors.add(entity.getId());
	}

	private static boolean hasActors(ServerLevel level) {
		for (Entity entity : level.getAllEntities()) {
			if (entity.getTags().contains(ACTOR)) return true;
		}

		return false;
	}

	private static @Nullable LivingEntity victim(ServerLevel level) {
		for (Entity entity : level.getAllEntities()) {
			if (entity instanceof LivingEntity living && !entity.isRemoved() && EngineDoor.isForeign(entity) && (!hasActors(level) || entity.getTags().contains(ACTOR))) return living;
		}

		return null;
	}

	/** Before the engine looks whether something happened in this tick. */
	public static void endTick() {
		if (WANTED.isEmpty()) return;

		try {
			switch (step) {
			case PROVOKE -> {
				if (current != null) look();
			}
			case LOOK -> {
				results.get(results.size() - 1).getAsJsonObject().addProperty("areasInNextTick", turns.stream().anyMatch(Turn::hasArea));
				EngineDoor.startAgain();
				step = Step.GO_ON;
			}
			case GO_ON -> {
				results.get(results.size() - 1).getAsJsonObject().addProperty("areasAfterwards", turns.stream().anyMatch(Turn::hasArea));
				current = null;
				actors.clear();
				next++;
				step = Step.PROVOKE;
				if (next == WANTED.size()) System.out.println("weft-testkit: all faults are done");
			}
			}

			if (!results.isEmpty()) Files.writeString(OUTPUT, results + "\n");
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	private static void look() throws IOException {
		JsonObject result = EngineDoor.state();
		result.addProperty("fault", current.name());
		result.addProperty("outcome", outcome);

		List<Integer> afterwards = turns.stream().filter(turn -> !turn.hasArea).map(turn -> members.indexOf(turn.id)).toList();
		List<Integer> counts = members.stream().map(id -> (int) turns.stream().filter(turn -> turn.id == id).count()).toList();
		result.addProperty("afterwards", afterwards.size());
		result.addProperty("inOrder", afterwards.equals(afterwards.stream().sorted().toList()));
		result.addProperty("members", members.size());
		result.addProperty("withoutTurn", Collections.frequency(counts, 0));
		result.addProperty("withSecondTurn", counts.stream().filter(count -> count > 1).count());
		results.add(result);

		leftovers.forEach(Entity::discard);
		leftovers.clear();
		boolean isLast = next == WANTED.size() - 1;
		if (isLast) Files.writeString(OUTPUT, results + "\n");
		if (current == Fault.CRASH) throw new IllegalStateException("for the test: this tick ends with an exception");
		step = Step.LOOK;
		if (!EngineDoor.hasToStop()) return;

		if (isLast) {
			System.out.println("weft-testkit: this is the last fault, so the engine has to stop the server");
			next = WANTED.size();
			step = Step.PROVOKE;
			current = null;
		} else {
			EngineDoor.goOn();
		}
	}

	/** A message that a player gets. */
	public static void hear(String player, String text) {
		if (!WANTED.isEmpty()) System.out.println("weft-testkit: " + player + " reads: " + text);
	}

	/** Whether this entity cannot be saved. */
	public static boolean isBroken(Entity entity) {
		return WANTED.contains(Fault.BROKEN_ENTITY) && entity.getTags().contains("weft_broken");
	}
}
