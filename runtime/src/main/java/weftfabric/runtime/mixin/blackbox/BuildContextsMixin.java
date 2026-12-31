/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.blackbox;

import java.util.List;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import weftfabric.runtime.blackbox.BlackBox;

import net.minecraft.commands.ExecutionCommandSource;
import net.minecraft.commands.execution.ChainModifiers;
import net.minecraft.commands.execution.ExecutionContext;
import net.minecraft.commands.execution.Frame;
import net.minecraft.commands.execution.tasks.BuildContexts;

/** The first step of a command, which also finds the entities and places of {@code execute}. */
@Mixin(BuildContexts.class)
abstract class BuildContextsMixin<T extends ExecutionCommandSource<T>> {
	@Shadow
	@Final
	private String commandInput;

	@Inject(method = "execute", at = @At("HEAD"))
	private void weft$note(T source, List<T> sources, ExecutionContext<T> context, Frame frame, ChainModifiers modifiers, CallbackInfo ci) {
		if (BlackBox.ON) BlackBox.pass().runs(commandInput, frame.depth());
	}
}
