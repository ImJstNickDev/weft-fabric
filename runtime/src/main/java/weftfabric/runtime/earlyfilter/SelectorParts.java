/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.earlyfilter;

import java.util.List;
import java.util.function.Predicate;

import org.jetbrains.annotations.Nullable;

import net.minecraft.advancements.critereon.MinMaxBounds;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.entity.EntityTypeTest;

/** The parts of an entity selector that vanilla does not show. */
public interface SelectorParts {
	EntityTypeTest<Entity, ?> weft$type();

	/** What each entity is asked first, in this order. */
	List<Predicate<Entity>> weft$conditions();

	/** The option {@code distance=}. Asked after all other conditions. */
	@Nullable MinMaxBounds.Doubles weft$range();

	/** True for {@code @s}, {@code @e} and so on, false for the name or the id of an entity. */
	boolean weft$hasNoName();

	/** True if distances are measured from the place where the command runs. */
	boolean weft$isCentered();

	/** True if the selector gives everything it finds in the order of the table of entities. */
	boolean weft$givesAll();
}
