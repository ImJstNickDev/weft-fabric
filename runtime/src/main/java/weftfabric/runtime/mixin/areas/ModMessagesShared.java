/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.areas;

import java.util.Map;

import org.spongepowered.asm.mixin.Dynamic;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import weftfabric.launch.SharedState;
import weftfabric.runtime.areas.ModFields;
import weftfabric.runtime.areas.ModTables;

import net.minecraft.network.chat.MutableComponent;

/** Server Messages changes the text when a mob with a name or a pet dies. */
abstract class ModMessagesShared {
	@Mixin(MutableComponent.class)
	abstract static class OfText {
		@Dynamic("added by Server Messages")
		@Shadow(remap = false)
		@SharedState.Context(by = ModFields.class, read = "isParsing", reads = 1, write = "setParsing", writes = 5)
		private static boolean parsing;
	}

	@Pseudo
	@Mixin(targets = "de.arvitus.servermessages.ContextStore", remap = false)
	abstract static class OfContexts {
		@Shadow
		@Final
		@SharedState.Replace(by = ModTables.class, method = "messageContexts", count = 1)
		private Map<String, ?> data;
	}

	@Pseudo
	@Mixin(targets = "de.arvitus.servermessages.Config", remap = false)
	abstract static class OfConfig {
		@Shadow
		@SharedState.Replace(by = ModTables.class, method = "locked", count = 1)
		private static Map<?, ?> cache;
	}
}
