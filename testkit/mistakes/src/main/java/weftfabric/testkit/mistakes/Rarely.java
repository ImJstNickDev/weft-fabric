/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.mistakes;

import java.io.IOException;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.SplittableRandom;
import java.util.TreeMap;

import com.google.gson.Gson;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;

/**
 * Says when a mistake happens that needs bad luck, for example two threads in the same slot. Several such mistakes run on one
 * server, each in machines of its own: those whose names begin with the name of the mistake.
 */
public final class Rarely {
	private static final Path FOLDER = Path.of("weftkit");
	private static final int AROUND = 8;
	private static final Map<String, Rarely> ALL = read();

	private final transient int every;
	private final transient List<Box> boxes;
	/** Its own random numbers, because one that is taken from the game would change everything else as well. */
	private final transient SplittableRandom luck;
	private int chances;
	private int times;

	static {
		Runtime.getRuntime().addShutdownHook(new Thread(Rarely::write));
	}

	private Rarely(int every, List<Box> boxes, SplittableRandom luck) {
		this.every = every;
		this.boxes = boxes;
		this.luck = luck;
	}

	/** Only for moments in which the mistake would do harm, because they are counted. */
	public static boolean now(String mistake, Level level, BlockPos pos) {
		Rarely rarely = ALL.get(mistake);

		if (rarely.boxes.stream().noneMatch(box -> box.contains(level, pos))) {
			return false;
		}

		rarely.chances++;

		if (rarely.luck.nextInt(rarely.every) != 0) {
			return false;
		}

		rarely.times++;
		write(); // perhaps the server is killed soon
		return true;
	}

	public static boolean now(String mistake, Entity entity) {
		return now(mistake, entity.level(), entity.blockPosition());
	}

	private static Map<String, Rarely> read() {
		Map<String, Rarely> all = new TreeMap<>();

		try (Reader reader = Files.newBufferedReader(FOLDER.resolve("scenario.json"))) {
			Plan plan = new Gson().fromJson(reader, Plan.class);

			for (String name : Mistakes.NAMES) {
				List<Box> boxes = plan.boxes.stream().filter(box -> box.name.startsWith(name + " ")).toList();
				all.put(name, new Rarely(Mistakes.every(name), boxes, new SplittableRandom(31 * plan.seed + name.hashCode())));
			}

			return all;
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	/** How often each one could have happened, and how often it did. */
	private static void write() {
		try {
			Files.writeString(FOLDER.resolve("mistakes.json"), new Gson().toJson(ALL) + "\n");
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	private record Plan(long seed, List<Box> boxes) {
	}

	private record Box(String name, String dimension, int[] from, int[] to) {
		boolean contains(Level level, BlockPos pos) {
			return pos.getX() >= from[0] - AROUND && pos.getX() <= to[0] + AROUND && pos.getZ() >= from[2] - AROUND && pos.getZ() <= to[2] + AROUND
					&& level.dimension().location().toString().equals(dimension);
		}
	}
}
