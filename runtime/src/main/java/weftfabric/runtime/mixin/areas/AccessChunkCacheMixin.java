/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.areas;

import java.util.concurrent.CompletableFuture;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Dynamic;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import weftfabric.runtime.areas.Access;

import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ChunkResult;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.Ticket;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;

/** Later than Lithium's own mixin, which writes {@code getChunk} anew and adds what is used here. */
@Mixin(value = ServerChunkCache.class, priority = 1500)
abstract class AccessChunkCacheMixin implements Access.Chunks {
	@Shadow
	@Final
	ServerLevel level;

	@Shadow
	@Final
	public ChunkMap chunkMap;

	/** The number of the tick. */
	@Dynamic("added by Lithium")
	@Shadow(remap = false)
	private long time;

	@Shadow
	public abstract @Nullable ChunkAccess getChunk(int x, int z, ChunkStatus status, boolean create);

	@Shadow
	public abstract void addTicket(Ticket ticket, ChunkPos pos);

	@Override
	public ServerLevel weft$level() {
		return level;
	}

	@Override
	public @Nullable ChunkHolder weft$holder(long chunk) {
		return ((AccessChunkMapInvoker) chunkMap).weft$visibleHolder(chunk);
	}

	@Override
	public boolean weft$isAskedFirst(ChunkHolder holder) {
		return ((Access.Holder) holder).weft$isAskedFirst(time);
	}

	/** Like Lithium's own method. The feature asked-chunks hears of it, and an area only calls this at rest. */
	@Override
	public void weft$giveTicket(int x, int z, int ticketLevel) {
		addTicket(new Ticket(TicketType.UNKNOWN, ticketLevel), new ChunkPos(x, z));
	}

	@Override
	public @Nullable ChunkAccess weft$ask(int x, int z, ChunkStatus status, boolean create) {
		return getChunk(x, z, status, create);
	}

	@Dynamic("added by Lithium")
	@WrapOperation(method = "getChunk(IILnet/minecraft/world/level/chunk/status/ChunkStatus;Z)Lnet/minecraft/world/level/chunk/ChunkAccess;", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerChunkCache;getChunkOffThread(IILnet/minecraft/world/level/chunk/status/ChunkStatus;Z)Lnet/minecraft/world/level/chunk/ChunkAccess;"))
	private @Nullable ChunkAccess weft$answerArea(ServerChunkCache chunks, int x, int z, ChunkStatus status, boolean create, Operation<ChunkAccess> original) {
		return Access.isArea() ? Access.chunk(this, x, z, status, create) : original.call(chunks, x, z, status, create);
	}

	@Inject(method = "getChunkNow", at = @At("HEAD"), cancellable = true)
	private void weft$answerAreaNow(int x, int z, CallbackInfoReturnable<LevelChunk> cir) {
		if (Access.isArea()) cir.setReturnValue(Access.chunkNow(this, x, z));
	}

	@WrapMethod(method = "getChunkFuture")
	private CompletableFuture<ChunkResult<ChunkAccess>> weft$answerAreaLater(int x, int z, ChunkStatus status, boolean create, Operation<CompletableFuture<ChunkResult<ChunkAccess>>> original) {
		return Access.isArea() ? Access.chunkLater(this, x, z, () -> original.call(x, z, status, create)) : original.call(x, z, status, create);
	}
}
