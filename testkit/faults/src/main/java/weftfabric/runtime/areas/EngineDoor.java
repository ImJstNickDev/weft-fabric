/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.areas;

import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;

import com.google.gson.JsonObject;
import org.jetbrains.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.levelgen.Heightmap;

import net.fabricmc.loader.api.FabricLoader;

/** Lets the test mod look into the engine and break it. It is in the package of the engine, because most of it is not public. */
public final class EngineDoor {
	private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("weft-fabric/areas-stopped.txt");

	private EngineDoor() {
	}

	/** Whether the calling thread is in the middle of a round. */
	public static boolean isInTurn() {
		return Turn.get() instanceof Here;
	}

	/** Whether the calling thread works for an area, also in a turn that is alone. */
	public static boolean hasArea() {
		return Here.get() != null;
	}

	public static boolean isAreaThread() {
		return Thread.currentThread() instanceof AreaThread;
	}

	/** Something high above another area of the level, where nothing is. */
	public static @Nullable BlockPos foreignPlace(ServerLevel level) {
		Here here = Here.get();

		for (Cell cell : ground(here).land().cells()) {
			if (cell.area == null || !here.isForeign(level, cell.x << Cell.SHIFT, cell.z << Cell.SHIFT)) continue;

			for (int i = 0; i < 1 << 2 * Cell.SHIFT; i++) {
				int x = (cell.x << Cell.SHIFT) + (i >> Cell.SHIFT), z = (cell.z << Cell.SHIFT) + (i & 3);
				if (cell.chunk(x, z) != null) return new BlockPos(x * 16 + 8, level.getMaxY() - 8, z * 16 + 8);
			}
		}

		return null;
	}

	public static boolean isForeign(Entity entity) {
		return Here.get().isForeign(entity.level(), entity.chunkPosition().x, entity.chunkPosition().z);
	}

	/** Some place on the own land. */
	public static BlockPos ownPlace(Entity entity) {
		return entity.blockPosition().atY(entity.level().getHeight(Heightmap.Types.MOTION_BLOCKING, entity.getBlockX(), entity.getBlockZ()) + 20);
	}

	/** A late call of a kind that the engine knows. */
	public static void leave(Runnable call) {
		Exits.leave(Crossing.KILL, () -> {
			call.run();
			return null;
		});
	}

	public static void addNote(Runnable note) {
		Here.get().notes.add(note);
	}

	/** As if the area with this land stood in the middle of a turn. */
	public static void pretendToWait(BlockPos pos, boolean isWaiting) {
		LevelGround ground = ground(Here.get());
		Area area = ground.land().cellAt(pos.getX() >> 4, pos.getZ() >> 4).area;
		set(Here.class, "isWaiting", ground.contextOf(area), isWaiting);
	}

	/** Who had his turn in the loop that runs, as the engine knows it. */
	public static boolean[] hadTurn() {
		Object fork = get(Round.class, "rest", ground(Here.get()).round());
		return (boolean[]) get(Fork.class, "hadTurn", fork);
	}

	/** Those who have a turn in the loop that runs. */
	public static List<?> members() {
		Object fork = get(Round.class, "rest", ground(Here.get()).round());
		return (List<?>) get(Fork.class, "members", fork);
	}

	/** Nobody wants to wait five minutes. */
	public static void shortenDeadline(int seconds) {
		Object deadline = get(SafeStop.class, "DEADLINE", null);
		set(Deadline.class, "mostForTick", deadline, Duration.ofSeconds(seconds));
		set(Deadline.class, "mostForStop", deadline, Duration.ofSeconds(seconds));
	}

	/** What the engine says about itself. */
	public static JsonObject state() throws IOException {
		JsonObject state = new JsonObject();
		state.addProperty("stopped", Guard.isStopped());
		state.addProperty("surprises", Guard.surprises());
		state.addProperty("damages", Guard.damages());
		state.addProperty("reason", Guard.reason());
		state.addProperty("file", Files.exists(FILE) ? Files.readString(FILE) : "");
		return state;
	}

	/** Whether the engine will stop the server at the end of this tick. */
	public static boolean hasToStop() {
		return Guard.mayBeDamaged();
	}

	/** It will not, because other faults have to come. */
	public static void goOn() {
		Guard.takeNews();
	}

	/** As if the owner had deleted the file and the server had started again. */
	public static void startAgain() throws IOException {
		Files.deleteIfExists(FILE);
		Guard.start(FILE);
	}

	private static LevelGround ground(Here here) {
		return (LevelGround) get(Here.class, "ground", here);
	}

	private static Object get(Class<?> type, String name, @Nullable Object from) {
		try {
			return field(type, name).get(from);
		} catch (ReflectiveOperationException e) {
			throw new IllegalStateException("the engine has changed", e);
		}
	}

	private static void set(Class<?> type, String name, Object in, Object value) {
		try {
			field(type, name).set(in, value);
		} catch (ReflectiveOperationException e) {
			throw new IllegalStateException("the engine has changed", e);
		}
	}

	private static Field field(Class<?> type, String name) throws NoSuchFieldException {
		Field field = type.getDeclaredField(name);
		field.setAccessible(true);
		return field;
	}
}
