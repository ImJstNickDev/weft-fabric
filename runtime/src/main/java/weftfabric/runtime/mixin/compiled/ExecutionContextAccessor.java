/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.compiled;

import java.util.List;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.commands.execution.CommandQueueEntry;
import net.minecraft.commands.execution.ExecutionContext;

@Mixin(ExecutionContext.class)
public interface ExecutionContextAccessor {
	@Accessor("commandQuota")
	int weft$getCommandQuota();

	/** What the running entry has put into the queue so far. */
	@Accessor("newTopCommands")
	List<CommandQueueEntry<?>> weft$getNewTopCommands();
}
