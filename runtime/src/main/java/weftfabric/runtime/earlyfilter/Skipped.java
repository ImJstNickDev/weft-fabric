/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.earlyfilter;

import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.selector.EntitySelector;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;

/** Never executed, see docs/architecture.md. All that the stages behind {@code as} do for an entity they drop. */
final class Skipped {
	private Skipped() { }

	static void methods(CommandContext<CommandSourceStack> context, CommandSourceStack source, EntitySelector selector, ServerLevel level, Entity entity) throws CommandSyntaxException {
		source.withEntity(entity);
		source.withLevel(level);
		source.withPosition(Vec3.ZERO);
		source.withRotation(Vec2.ZERO);
		EntityArgument.getOptionalEntities(context, "");
		selector.findEntities(source);
		selector.findPlayers(source);
	}
}
