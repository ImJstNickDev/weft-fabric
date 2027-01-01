/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.mistakes.mixin.leavelate;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.core.SectionPos;
import net.minecraft.server.level.DistanceManager;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.Ticket;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.TicketStorage;

@Mixin(DistanceManager.class)
abstract class DistanceManagerMixin {
	@Unique
	private static final TicketType STAY = new TicketType(200, TicketType.FLAG_LOADING | TicketType.FLAG_SIMULATION | TicketType.FLAG_KEEP_DIMENSION_ACTIVE);

	@Shadow
	@Final
	TicketStorage ticketStorage;

	@Shadow
	private int getPlayerTicketLevel() {
		throw new AssertionError();
	}

	@Inject(method = "removePlayer", at = @At("HEAD"))
	private void weft$stay(SectionPos pos, ServerPlayer player, CallbackInfo info) {
		ticketStorage.addTicket(new Ticket(STAY, getPlayerTicketLevel()), pos.chunk());
	}
}
