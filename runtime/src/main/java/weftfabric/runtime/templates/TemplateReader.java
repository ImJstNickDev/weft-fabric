/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.templates;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

import org.jetbrains.annotations.Nullable;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

/** Reads templates before the game asks for them, or only their outline. Every thread may call it. */
public final class TemplateReader {
	private static final ThreadLocal<Boolean> ONLY_OUTLINE = new ThreadLocal<>();

	private final TemplateShelf shelf;
	private final Map<ResourceLocation, StructureTemplate> outlines = new ConcurrentHashMap<>();
	/** How often something was replaced. What was read before that may be out of date. */
	private int changes;

	public TemplateReader(TemplateShelf shelf) {
		this.shelf = shelf;
	}

	/** Returns a template that has its size but no blocks. Null if the game has the whole template already, or if there is none. */
	public @Nullable StructureTemplate outline(ResourceLocation name) {
		if (shelf.weft$kept(name) != null) return null;

		StructureTemplate known = outlines.get(name);
		if (known != null) return known;

		int before = changes();
		StructureTemplate outline = readOutline(name);
		if (outline != null) remember(name, outline, before);

		return outline;
	}

	private @Nullable StructureTemplate readOutline(ResourceLocation name) {
		ONLY_OUTLINE.set(true);

		try {
			return shelf.weft$read(name).orElse(null);
		} finally {
			ONLY_OUTLINE.remove();
		}
	}

	/** Returns what the game makes a template of. Without blocks there is nothing to convert, and that takes nearly all the time. */
	public static CompoundTag content(CompoundTag saved) {
		if (ONLY_OUTLINE.get() == null) return saved;

		CompoundTag content = NbtUtils.addCurrentDataVersion(new CompoundTag());
		Tag size = saved.get("size");
		if (size != null) content.put("size", size);

		return content;
	}

	/** Afterwards the game has this template. */
	public void read(ResourceLocation name) {
		if (shelf.weft$kept(name) != null) return;

		int before = changes();
		keep(name, shelf.weft$read(name), before);
	}

	/** Called right before the game forgets this template. */
	public synchronized void forget(ResourceLocation name) {
		changes++;
		outlines.remove(name);
	}

	/** Lets the game forget all templates and take the new files. Who began to read in the middle of that would keep something old. */
	public synchronized void forgetAll(Runnable game) {
		changes++;
		outlines.clear();
		game.run();
	}

	private synchronized int changes() {
		return changes;
	}

	/** The game cannot forget anything while this or the next method runs, so nothing old comes back. */
	private synchronized void remember(ResourceLocation name, StructureTemplate outline, int before) {
		if (changes == before) outlines.put(name, outline);
	}

	private synchronized void keep(ResourceLocation name, Optional<StructureTemplate> template, int before) {
		if (changes == before) shelf.weft$keep(name, template);
	}
}
