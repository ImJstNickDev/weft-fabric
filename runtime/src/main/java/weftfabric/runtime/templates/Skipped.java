/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.templates;

import weftfabric.runtime.mixin.templates.SinglePoolElementInvoker;

import net.minecraft.core.HolderGetter;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;

/** Never executed, see docs/architecture.md. */
final class Skipped {
	private Skipped() { }

	static void methods(SinglePoolElementInvoker element, StructureTemplateManager templates, ResourceLocation name) {
		element.weft$getTemplate(templates);
		templates.getOrCreate(name);
		templates.get(name);
	}

	/** These still run, but they get no blocks. Another mod could make the size depend on them. */
	static void methodsWithoutBlocks(StructureTemplateManager templates, StructureTemplate template, HolderGetter<Block> blocks, CompoundTag saved) {
		templates.readStructure(saved);
		template.load(blocks, saved);
	}
}
