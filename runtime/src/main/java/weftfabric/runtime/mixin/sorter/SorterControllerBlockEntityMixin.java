/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.sorter;

import java.util.Queue;
import java.util.Set;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import cz.lukesmith.automaticsorter.block.entity.FilterBlockEntity;
import cz.lukesmith.automaticsorter.block.entity.SorterControllerBlockEntity;
import cz.lukesmith.automaticsorter.inventory.inventoryAdapters.IInventoryAdapter;
import cz.lukesmith.automaticsorter.inventory.inventoryAdapters.NoInventoryAdapter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import weftfabric.runtime.sorter.SorterNetwork;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;

@Mixin(SorterControllerBlockEntity.class)
abstract class SorterControllerBlockEntityMixin {
	@Unique
	private final SorterNetwork weft$network = new SorterNetwork();
	/** Only for verify mode. */
	@Unique
	private boolean weft$watching;

	@Shadow(remap = false)
	private static int tryToTransferItem(Level level, FilterBlockEntity filter, BlockPos pos, IInventoryAdapter root, int most) {
		throw new AssertionError();
	}

	/** The condition of the loop over all pipes. Before its first round, {@code visited} is empty. */
	@WrapOperation(method = "tick", at = @At(value = "INVOKE", target = "Ljava/util/Queue;isEmpty()Z"), remap = false)
	private boolean weft$useKnownNetwork(Queue<BlockPos> queue, Operation<Boolean> original, @Local(argsOnly = true) Level level, @Local Set<BlockPos> visited,
			@Local IInventoryAdapter root, @Local(ordinal = 0) int most) {
		if (!SorterNetwork.ON || !visited.isEmpty() || root instanceof NoInventoryAdapter) return original.call(queue);

		if (SorterNetwork.VERIFY == null && weft$network.run(level, queue.element(), root, most, SorterControllerBlockEntityMixin::tryToTransferItem)) return true;

		weft$watching = SorterNetwork.VERIFY != null && weft$network.expect(level, queue.element(), most);
		return original.call(queue);
	}

	@WrapOperation(
			method = "tick",
			at = @At(value = "INVOKE", target = "Lcz/lukesmith/automaticsorter/block/entity/SorterControllerBlockEntity;tryToTransferItem"),
			remap = false
	)
	private int weft$watchOffer(Level level, FilterBlockEntity filter, BlockPos pos, IInventoryAdapter root, int most, Operation<Integer> original) {
		return weft$watching ? weft$network.watch(level, filter, pos, root, most, original::call) : original.call(level, filter, pos, root, most);
	}

	@Inject(method = "tick", at = @At("RETURN"), remap = false)
	private void weft$compare(CallbackInfo info) {
		if (weft$watching) weft$network.compare();
		weft$watching = false;
	}
}
