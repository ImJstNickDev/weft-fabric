/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.compiled;

import com.mojang.brigadier.context.ContextChain;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import weftfabric.runtime.compiled.CompiledFunctions;
import weftfabric.runtime.compiled.CompiledLine;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.ExecutionCommandSource;
import net.minecraft.commands.execution.tasks.BuildContexts;

/** The lines of a function are made anew on every reload. */
@Mixin(BuildContexts.class)
abstract class BuildContextsMixin<T extends ExecutionCommandSource<T>> implements CompiledLine.Holder {
	@Shadow
	@Final
	private String commandInput;

	@Shadow
	@Final
	private ContextChain<T> command;

	@Unique
	private int weft$runs;

	@Unique
	private @Nullable CompiledLine weft$line;

	@Override
	@SuppressWarnings("unchecked")
	public @Nullable CompiledLine weft$line() {
		if (weft$runs < CompiledLine.RUNS && ++weft$runs == CompiledLine.RUNS) {
			weft$line = CompiledLine.of(commandInput, (ContextChain<CommandSourceStack>) (Object) command, CompiledFunctions.VERIFY);
		}

		return weft$line;
	}
}
