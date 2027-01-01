/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.mistakes.mixin.eventtwice;

import java.util.ArrayList;
import java.util.List;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import it.unimi.dsi.fastutil.objects.ObjectLinkedOpenHashSet;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.BlockEventData;

@Mixin(ServerLevel.class)
abstract class ServerLevelMixin {
	@Unique
	private final List<Object> weft$again = new ArrayList<>();

	@WrapOperation(method = "blockEvent", at = @At(value = "INVOKE", remap = false,
			target = "Lit/unimi/dsi/fastutil/objects/ObjectLinkedOpenHashSet;add(Ljava/lang/Object;)Z"))
	private boolean weft$keepBoth(ObjectLinkedOpenHashSet<BlockEventData> events, Object event, Operation<Boolean> original) {
		boolean added = original.call(events, event);
		if (!added) weft$again.add(event);
		return added;
	}

	@WrapOperation(method = "runBlockEvents", at = @At(value = "INVOKE", remap = false,
			target = "Lit/unimi/dsi/fastutil/objects/ObjectLinkedOpenHashSet;removeFirst()Ljava/lang/Object;"))
	private Object weft$onceMore(ObjectLinkedOpenHashSet<BlockEventData> events, Operation<Object> original) {
		Object first = original.call(events);
		if (weft$again.remove(first)) events.add((BlockEventData) first);
		return first;
	}
}
