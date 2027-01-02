/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.areas;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import org.spongepowered.asm.mixin.Mixin;
import weftfabric.runtime.areas.Notes;

import net.minecraft.server.level.Ticket;
import net.minecraft.world.level.TicketStorage;

/** A flying ender pearl keeps its chunk loaded. The game looks at the tickets at rest, and no turn asks whether one was new. */
@Mixin(TicketStorage.class)
abstract class TablesTicketMixin {
	@WrapMethod(method = "addTicket(JLnet/minecraft/server/level/Ticket;)Z")
	private boolean weft$noteTicket(long chunk, Ticket ticket, Operation<Boolean> original) {
		return Notes.make(() -> original.call(chunk, ticket), true);
	}

	@WrapMethod(method = "removeTicket(JLnet/minecraft/server/level/Ticket;)Z")
	private boolean weft$noteEnd(long chunk, Ticket ticket, Operation<Boolean> original) {
		return Notes.make(() -> original.call(chunk, ticket), true);
	}
}
