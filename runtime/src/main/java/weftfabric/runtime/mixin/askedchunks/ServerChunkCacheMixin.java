/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.askedchunks;

import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import weftfabric.runtime.askedchunks.AskedChunks;

import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.Ticket;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.TicketStorage;

@Mixin(ServerChunkCache.class)
abstract class ServerChunkCacheMixin {
	@Shadow
	@Final
	private TicketStorage ticketStorage;

	@Shadow
	@Final
	private ServerLevel level;

	@Unique
	private final AskedChunks weft$askedChunks = new AskedChunks();

	@Shadow
	protected abstract @Nullable ChunkHolder getVisibleChunkIfPresent(long chunk);

	/** The type of the ticket is only used for questions. */
	@Inject(method = "addTicket", at = @At("RETURN"))
	private void weft$letItStay(Ticket ticket, ChunkPos pos, CallbackInfo info) {
		if (ticket.getType() != TicketType.UNKNOWN) return;

		boolean stays = weft$isMissing(pos, ticket.getTicketLevel()) ? weft$askedChunks.isAskedAgain(pos.toLong(), level.getServer().getTickCount()) : weft$isStaying(pos);
		if (stays) ticketStorage.addTicket(new Ticket(AskedChunks.type(), ticket.getTicketLevel()), pos);
	}

	@Unique
	private boolean weft$isMissing(ChunkPos pos, int level) {
		ChunkHolder holder = getVisibleChunkIfPresent(pos.toLong());
		return holder == null || holder.getTicketLevel() > level;
	}

	@Unique
	private boolean weft$isStaying(ChunkPos pos) {
		for (Ticket ticket : ticketStorage.getTickets(pos.toLong())) {
			if (ticket.getType() == AskedChunks.type()) return true;
		}

		return false;
	}
}
