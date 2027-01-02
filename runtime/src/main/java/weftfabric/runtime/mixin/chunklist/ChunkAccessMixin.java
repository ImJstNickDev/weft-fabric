/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.chunklist;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import weftfabric.runtime.chunklist.ChunkLists;
import weftfabric.runtime.chunklist.Inhabited;
import weftfabric.runtime.chunklist.InhabitedClock;

import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkAccess;

@Mixin(ChunkAccess.class)
abstract class ChunkAccessMixin implements Inhabited {
	@Shadow
	private long inhabitedTime;

	/** Null while the chunk is in no list. */
	@Unique
	private @Nullable InhabitedClock weft$clock;

	/** What the clock said when the inhabited time was last right. In verify mode: when it was zero. */
	@Unique
	private long weft$start;

	@Unique
	private int weft$lastTurn;

	@Shadow
	public abstract void incrementInhabitedTime(long ticks);

	@Shadow
	public abstract ChunkPos getPos();

	@Override
	public void weft$start(InhabitedClock clock) {
		weft$clock = clock;
		weft$start = clock.total();
		if (ChunkLists.VERIFY != null) weft$start -= inhabitedTime;
	}

	@Override
	public void weft$stop() {
		weft$addUp();
		weft$clock = null;
	}

	@Override
	public boolean weft$isCounted() {
		return weft$clock != null;
	}

	@Override
	public int weft$lastTurn() {
		return weft$lastTurn;
	}

	@Override
	public void weft$setLastTurn(int tick) {
		weft$lastTurn = tick;
	}

	/** The mod Inhabitor marks the chunk for saving when the time grows, so this calls the method of the game. */
	@Unique
	private void weft$addUp() {
		if (weft$clock == null) return;
		long ticks = weft$clock.since(weft$start, this);

		if (ChunkLists.VERIFY != null) {
			weft$compare(ticks);
		} else if (ticks != 0) {
			weft$start += ticks;
			incrementInhabitedTime(ticks);
		}
	}

	@Unique
	private void weft$compare(long ours) {
		ChunkLists.VERIFY.compare(true, ours == inhabitedTime, () -> "inhabited time of the chunk " + getPos() + " is " + inhabitedTime + ", not " + ours);
		weft$start += ours - inhabitedTime;
	}

	@WrapMethod(method = "getInhabitedTime")
	private long weft$read(Operation<Long> original) {
		long ret = original.call();
		if (weft$clock == null) return ret;
		long ticks = weft$clock.since(weft$start, this);
		if (ChunkLists.VERIFY == null) return ret + ticks;
		weft$compare(ticks);
		return ret;
	}

	@WrapMethod(method = "setInhabitedTime")
	private void weft$write(long value, Operation<Void> original) {
		weft$addUp();
		original.call(value);
		if (ChunkLists.VERIFY != null && weft$clock != null) weft$start += weft$clock.since(weft$start, this) - inhabitedTime;
	}

	@Inject(method = "tryMarkSaved", at = @At("HEAD"))
	private void weft$addUpForSaving(CallbackInfoReturnable<Boolean> info) {
		weft$addUp();
	}
}
