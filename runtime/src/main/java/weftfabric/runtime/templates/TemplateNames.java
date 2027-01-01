/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.templates;

import java.util.LinkedHashSet;
import java.util.Set;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;

/**
 * The templates that the saved pieces of structures will ask for. Pieces of a mod that are saved in a way of their own are
 * not found, then the server thread reads them.
 *
 * @param outlines those that are only asked for their size
 */
record TemplateNames(Set<ResourceLocation> outlines, Set<ResourceLocation> whole) {
	static TemplateNames of(CompoundTag starts) {
		TemplateNames names = new TemplateNames(new LinkedHashSet<>(), new LinkedHashSet<>());

		for (String structure : starts.keySet()) {
			starts.getCompoundOrEmpty(structure).getListOrEmpty("Children").compoundStream().forEach(piece -> {
				piece.getCompound("pool_element").ifPresent(element -> addElement(names.outlines, element));
				piece.getString("Template").ifPresent(name -> add(names.whole, folder(piece) + name));
			});
		}

		return names;
	}

	private static void addElement(Set<ResourceLocation> names, CompoundTag element) {
		element.getString("location").ifPresent(name -> add(names, name));
		element.getListOrEmpty("elements").compoundStream().forEach(part -> addElement(names, part));
	}

	private static void add(Set<ResourceLocation> names, String name) {
		ResourceLocation location = ResourceLocation.tryParse(name);
		if (location != null) names.add(location);
	}

	/** Two kinds of pieces save a short name. */
	private static String folder(CompoundTag piece) {
		return switch (piece.getStringOr("id", "")) {
		case "minecraft:ecp" -> "end_city/";
		case "minecraft:wmp" -> "woodland_mansion/";
		default -> "";
		};
	}
}
