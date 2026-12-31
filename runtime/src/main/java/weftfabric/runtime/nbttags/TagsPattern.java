/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.nbttags;

import java.util.Set;

import org.jetbrains.annotations.Nullable;
import weftfabric.launch.Features;
import weftfabric.runtime.Verify;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.world.entity.Entity;

/**
 * An NBT pattern like {@code {Tags:["a","b"]}}. Vanilla saves the whole entity to compare it; the answer only depends on
 * the scoreboard tags.
 */
public final class TagsPattern {
	public static final String FEATURE = "nbt-tags";
	private static final boolean ON = Features.isOn(FEATURE);
	private static final @Nullable Verify VERIFY = Features.isVerified(FEATURE) ? Verify.of(FEATURE) : null;
	/** Entity.TAG_LIST_CODEC refuses longer lists, vanilla then compares with an entity that has no tags at all. */
	private static final int MOST_TAGS = 1024;

	private final CompoundTag pattern;
	/** Null if the list contains something that is not a string, which no entity can match. */
	private final String @Nullable [] wanted;

	private TagsPattern(CompoundTag pattern, String @Nullable [] wanted) {
		this.pattern = pattern;
		this.wanted = wanted;
	}

	/** Returns null if the pattern asks for anything else. */
	public static @Nullable TagsPattern of(CompoundTag pattern) {
		if (!ON || pattern.size() != 1 || !(pattern.get("Tags") instanceof ListTag list)) return null;

		String[] wanted = new String[list.size()];

		for (int i = 0; i < wanted.length; i++) {
			if (!(list.get(i) instanceof StringTag(String value))) return new TagsPattern(pattern, null);

			wanted[i] = value;
		}

		return new TagsPattern(pattern, wanted);
	}

	/** Same answer as {@code NbtUtils.compareNbt(pattern, <saved entity>, true)}. */
	boolean matches(Set<String> tags) {
		// An entity without tags is saved without the key, so even an empty list does not match it.
		if (wanted == null || wanted.length == 0 || tags.size() < wanted.length) return false;

		for (String tag : wanted) {
			if (!tags.contains(tag)) return false;
		}

		return true;
	}

	/** Asks {@code original} only when needed. */
	public boolean matches(Entity entity, BooleanCheck original) {
		Set<String> tags = entity.getTags();
		if (tags.size() > MOST_TAGS) return original.check();
		if (VERIFY == null) return matches(tags);

		boolean ours = matches(tags);
		return VERIFY.compare(original.check(), ours, () -> pattern + " on " + entity.getType() + " with " + entity.getTags());
	}

	@FunctionalInterface
	public interface BooleanCheck {
		boolean check();
	}
}
