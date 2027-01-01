/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.templates;

import java.util.Optional;

import org.jetbrains.annotations.Nullable;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

/** The templates that the game has read so far and keeps. */
public interface TemplateShelf {
	/** Returns null if nobody asked for the template yet, and an empty answer if there is no such template. */
	@Nullable Optional<StructureTemplate> weft$kept(ResourceLocation name);

	/** Looks for a template where the game does and reads it, but does not keep it. */
	Optional<StructureTemplate> weft$read(ResourceLocation name);

	void weft$keep(ResourceLocation name, Optional<StructureTemplate> template);

	TemplateReader weft$reader();
}
