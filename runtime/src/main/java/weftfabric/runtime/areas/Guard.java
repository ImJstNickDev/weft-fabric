/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.areas;

import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

import com.mojang.logging.LogUtils;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;

import net.minecraft.world.level.Level;

/**
 * Writes down what must never happen while areas run, and ends their running side by side. From then on everything has one
 * thread, also after a restart, until the owner deletes the file. What else happens is up to {@link SafeStop}.
 *
 * <p>It never throws. Many places of the game swallow exceptions, and one in the middle of a turn would be worse than what it
 * tells: between "take" and "put" it loses or doubles an item.
 */
final class Guard {
	private static final Logger LOGGER = LogUtils.getLogger();
	/** With a stack each, for both kinds of faults. All others only count. */
	private static final int MOST_ENTRIES = 50;

	/** Null until the game starts. */
	private static volatile @Nullable StopFile file;
	private static volatile boolean isStopped;
	private static volatile boolean mayBeDamaged;
	/** Nobody has dealt with the last fault yet. */
	private static volatile boolean hasNews;
	/** Why one thread does everything. The first reason stays. */
	private static volatile @Nullable String reason;
	private static final AtomicInteger surprises = new AtomicInteger(), damages = new AtomicInteger();

	private Guard() { }

	/** Before the first tick. If the file is still there from an earlier time, areas do not run side by side. */
	static void start(Path path) {
		StopFile newFile = new StopFile(path);
		file = newFile;
		isStopped = mayBeDamaged = hasNews = false;
		reason = null;
		surprises.set(0);
		damages.set(0);

		if (newFile.exists()) {
			turnOff("the file " + path + " is there. Read it, and delete it if areas may run side by side again");
		} else if (!newFile.canBeMade()) {
			turnOff("the file " + path + " could not be written after a fault");
		}
	}

	/** One thread does everything from the next loop on, until the server starts again. */
	static void turnOff(String why) {
		if (reason == null) reason = why;
		isStopped = true;
		LOGGER.warn("[weft-fabric] One thread for all areas: {}.", why);
	}

	/** Whether everything has to run on one thread. */
	static boolean isStopped() {
		return isStopped;
	}

	/** Null if areas may run side by side. */
	static @Nullable String reason() {
		return reason;
	}

	/** Whether two threads may have changed the same thing. Then the server saves everything and stops. */
	static boolean mayBeDamaged() {
		return mayBeDamaged;
	}

	/** How many faults there were of each kind: unexpected ones, and those after which something may be damaged. */
	static int surprises() {
		return surprises.get();
	}

	static int damages() {
		return damages.get();
	}

	/** Whether there was a fault since the last call. Only the server thread asks, after a tick. */
	static boolean takeNews() {
		if (!hasNews) return false;

		hasNews = false;
		return true;
	}

	/** Any thread, in the middle of a turn. Who calls this also lets everybody stand. */
	static void report(Crossing crossing, Here here, @Nullable Level where, int blockX, int blockZ) {
		report(crossing.kind, () -> here.describeTurn() + ' ' + crossing.text + describe(where, blockX, blockZ), null);
	}

	/**
	 * Any thread, at any moment.
	 *
	 * @param cause null if the place of the call says enough
	 */
	static void report(Crossing.Kind kind, Supplier<String> text, @Nullable Throwable cause) {
		boolean isDamage = kind == Crossing.Kind.FAULT_B;
		if (isDamage) mayBeDamaged = true;
		isStopped = true;
		hasNews = true;

		try {
			SafeStop.startDeadline();
			if ((isDamage ? damages : surprises).incrementAndGet() > MOST_ENTRIES) return;

			write(isDamage ? "Fault B" : "Fault A", describe(text), cause);
		} catch (Throwable e) {
			// There is nobody to tell it to. What counts is already done.
		}
	}

	static String describe(@Nullable Level where, int blockX, int blockZ) {
		return where == null ? "" : " at x " + blockX + ", z " + blockZ + " in " + where.dimension().location();
	}

	/** Whatever is broken may be unable to tell its own name. */
	private static String describe(Supplier<String> text) {
		try {
			return text.get();
		} catch (Throwable e) {
			return "something that cannot be described because of " + e;
		}
	}

	private static void write(String fault, String what, @Nullable Throwable cause) {
		if (reason == null) reason = what;
		Throwable stack = cause == null ? new Throwable("Where it happened") : cause;
		StringBuilder text = new StringBuilder();
		text.append(fault).append(": ").append(what).append('\n');
		if (cause != null) text.append("    ").append(cause).append('\n');
		for (StackTraceElement line : stack.getStackTrace()) text.append("    at ").append(line).append('\n');

		addToFile(text.toString()); // first, because it matters most
		LOGGER.error("[weft-fabric] {} while areas ran side by side: {}. From now on one thread does everything, until {} was read and deleted.", fault, what, file, stack);
	}

	/** Adds a line for the owner, below the faults. */
	static void addToFile(String text) {
		file.add(LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS) + " " + text);
	}

	/** Writes what could not be written when it happened. Returns false if the next start would not know about it. */
	static boolean finishFile() {
		return file.write();
	}
}
