/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.partsave;

import java.util.Objects;
import java.util.Set;

import org.jetbrains.annotations.Nullable;
import weftfabric.launch.Features;
import weftfabric.runtime.Verify;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.storage.TagValueOutput;

/**
 * A command that wants one value of an entity, like {@code data get entity @s Health} or {@code @e[nbt={NoAI:1b}]}, makes
 * the game save the whole entity. For a player that is the inventory, the recipe book and much more. Here everything is
 * still saved, with all hooks of the mods, but the values nobody asked for are not turned into data.
 */
public final class PartSave {
	private static final String FEATURE = "part-save";
	private static final @Nullable Verify VERIFY = Features.isVerified(FEATURE) ? Verify.of(FEATURE) : null;
	/** What the next entity to be compared is saved for. Handed over this way because the method in between belongs to the game. */
	private static final ThreadLocal<Set<String>> WANTED = new ThreadLocal<>();

	/** An output that can be told which of its values matter. The others get some value, so it is as empty as it would be. */
	public interface Choosy {
		void weft$keepOnly(Set<String> names);
	}

	/** A question to the game about a saved entity. */
	@FunctionalInterface
	public interface Question<T, E extends Exception> {
		T ask() throws E;
	}

	private PartSave() { }

	/** @param names the values that matter, or null for all */
	public static <T, E extends Exception> T asking(@Nullable Set<String> names, Question<T, E> question) throws E {
		if (names == null) return question.ask();

		WANTED.set(names);

		try {
			return question.ask();
		} finally {
			WANTED.remove();
		}
	}

	/** Only the first output is meant, not those of whatever happens while it is filled. */
	public static @Nullable Set<String> takeWanted() {
		Set<String> names = WANTED.get();
		if (names != null) WANTED.remove();
		return names;
	}

	public static void prepare(TagValueOutput output, @Nullable Set<String> names) {
		if (names != null && VERIFY == null) ((Choosy) output).weft$keepOnly(names);
	}

	/** Called with the saved entity. In verify mode it is complete, so it is saved again in our way. */
	public static CompoundTag finish(CompoundTag saved, Entity entity, @Nullable Set<String> names) {
		if (VERIFY == null || names == null) return saved;

		TagValueOutput output = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, entity.registryAccess());
		((Choosy) output).weft$keepOnly(names);
		entity.saveWithoutId(output);
		CompoundTag ours = output.buildResult();
		VERIFY.countComparison();

		for (String name : names) {
			// Written by the caller after the entity.
			if (name.equals("SelectedItem")) continue;
			if (!Objects.equals(saved.get(name), ours.get(name))) VERIFY.report(() -> name + " of " + entity + ": " + ours.get(name) + " instead of " + saved.get(name));
		}

		return saved;
	}

	/** The value a path starts with, or null if it needs more than one. */
	public static @Nullable Set<String> start(String path) {
		int end = 0;
		while (end < path.length() && " \"'[].{}".indexOf(path.charAt(end)) < 0) end++;
		return end == 0 ? null : Set.of(path.substring(0, end));
	}
}
