/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.expiredtickets;

import java.util.Iterator;
import java.util.List;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.sugar.Local;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import weftfabric.runtime.expiredtickets.ExpiredTickets;

import net.minecraft.server.level.Ticket;
import net.minecraft.world.level.TicketStorage;

/**
 * Whoever asks for a chunk gives it a ticket for one tick, and hundreds of them run out in each tick. Nearly always a player
 * keeps the chunk at the same level, and then the game looks at all chunks around it for nothing.
 */
@Mixin(TicketStorage.class)
abstract class TicketStorageMixin {
	/** The lowest level of the tickets that have left this chunk just now. The lower, the more the chunk does. */
	@Unique
	private int weft$leaving = Integer.MAX_VALUE;
	/** The lowest level before any of them left, in verify mode. */
	@Unique
	private int weft$before;

	@Shadow
	private static int getTicketLevelAt(List<Ticket> tickets, boolean isSimulation) {
		throw new AssertionError();
	}

	@ModifyExpressionValue(method = "removeTicketIf", at = @At(value = "INVOKE", target = "Ljava/util/List;iterator()Ljava/util/Iterator;", remap = false))
	private Iterator<Ticket> weft$noteLevelBefore(Iterator<Ticket> tickets, @Local Long2ObjectMap.Entry<List<Ticket>> chunk) {
		if (ExpiredTickets.IS_VERIFIED) weft$before = getTicketLevelAt(chunk.getValue(), false);
		return tickets;
	}

	@ModifyExpressionValue(method = "removeTicketIf", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/TicketStorage$TicketPredicate;test(Lnet/minecraft/server/level/Ticket;J)Z"))
	private boolean weft$noteLevel(boolean leaves, @Local Ticket ticket) {
		if (leaves && ticket.getType().doesLoad()) weft$leaving = Math.min(weft$leaving, ticket.getTicketLevel());
		return leaves;
	}

	/** The first one is about loading. */
	@WrapWithCondition(method = "removeTicketIf", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/TicketStorage$ChunkUpdated;update(JIZ)V", ordinal = 0))
	private boolean weft$hasLevelChanged(TicketStorage.ChunkUpdated listener, long chunk, int left, boolean isLower) {
		int leaving = weft$leaving;
		weft$leaving = Integer.MAX_VALUE;
		return ExpiredTickets.changeLevel(weft$before, leaving, left);
	}
}
