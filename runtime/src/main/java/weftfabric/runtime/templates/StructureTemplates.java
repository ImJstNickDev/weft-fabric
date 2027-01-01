/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.templates;

import java.util.function.Supplier;

import com.mojang.datafixers.util.Either;
import com.mojang.logging.LogUtils;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import weftfabric.launch.Features;
import weftfabric.runtime.Verify;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;

/**
 * Structures that are already built only need the size of their templates.
 *
 * <p>When a chunk arrives where a structure begins, the game makes the pieces again and asks the template of each for its
 * size. It reads the whole template when it is needed for the first time since the start, and the server waits for that. Most
 * templates of data packs were made with an older version of the game and are converted each time they are read: 10 to 50
 * milliseconds on average, more than a second for the largest ones, and a structure can have a hundred. The size does not
 * change when a template is converted, so here only the size is read, and that beside the server thread together with the
 * chunk. Who wants the blocks gets the whole template from the game as always.
 */
public final class StructureTemplates {
	private static final String FEATURE = "structure-templates";
	private static final Logger LOGGER = LogUtils.getLogger();
	private static final @Nullable Verify VERIFY = Features.isVerified(FEATURE) ? Verify.of(FEATURE) : null;

	private StructureTemplates() { }

	/** Called with the saved starts of a chunk. Whatever goes wrong here, the chunk has to load as always. */
	public static void readAhead(ServerLevel level, CompoundTag starts) {
		if (level.getServer().isSameThread() || !Features.isOn(FEATURE)) return;

		try {
			TemplateReader reader = ((TemplateShelf) level.getStructureManager()).weft$reader();
			TemplateNames names = TemplateNames.of(starts);
			names.outlines().forEach(reader::outline);
			names.whole().forEach(reader::read);
		} catch (Exception | LinkageError | StackOverflowError e) {
			LOGGER.warn("[weft-fabric] could not read the templates of a chunk ahead", e);
		}
	}

	/** Called when a piece asks a template for its size and for nothing else. */
	public static StructureTemplate forSize(Either<ResourceLocation, StructureTemplate> template, StructureTemplateManager templates, Supplier<StructureTemplate> original) {
		ResourceLocation name = template.left().orElse(null);
		StructureTemplate outline = name == null ? null : ((TemplateShelf) templates).weft$reader().outline(name);
		if (VERIFY == null) return outline == null ? original.get() : outline;

		StructureTemplate whole = original.get();
		if (outline != null) VERIFY.compare(true, outline.getSize().equals(whole.getSize()), () -> "template " + name + " " + outline.getSize() + " instead of " + whole.getSize());
		return whole;
	}
}
