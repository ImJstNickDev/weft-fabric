/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.census;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.TreeMap;

import com.mojang.brigadier.CommandDispatcher;
import weftfabric.launch.Features;
import weftfabric.runtime.areas.AreaCount;
import weftfabric.runtime.areas.Areas;
import weftfabric.runtime.farmobs.FarMobs;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;

/** {@code /weft}: shows what weft-fabric knows about the running server. */
public final class WeftCommand {
	public static final boolean ON = Features.isOn("command");

	private WeftCommand() { }

	public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
		dispatcher.register(Commands.literal("weft").requires(source -> source.hasPermission(2))
				.executes(context -> print(context.getSource(), List.of(FarMobs.report(context.getSource().getServer().overworld()))))
				.then(Commands.literal("areas").executes(context -> print(context.getSource(), AreaCount.lastReport()))
						.then(Commands.literal("places").executes(context -> print(context.getSource(), AreaCount.dearestPlaces(context.getSource().getServer()))))
						// the level of /stop, because only a restart brings them back
						.then(Commands.literal("off").requires(source -> source.hasPermission(4)).executes(context -> print(context.getSource(), List.of(Areas.turnOff(context.getSource().getTextName()))))))
				.then(Commands.literal("census").executes(context -> print(context.getSource(), Census.ON ? Census.lastReport() : List.of("The census is off."))))
				.then(Commands.literal("features").executes(context -> print(context.getSource(), features()))));
	}

	private static List<String> features() {
		List<String> lines = new ArrayList<>();
		new TreeMap<>(Features.all()).forEach((name, state) -> lines.add(name + ": " + state.name().toLowerCase(Locale.ROOT)));
		return lines;
	}

	private static int print(CommandSourceStack source, List<String> lines) {
		for (String line : lines) source.sendSuccess(() -> Component.literal(line), false);
		return lines.size();
	}
}
