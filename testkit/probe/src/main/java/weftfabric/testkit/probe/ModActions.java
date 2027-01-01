/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.probe;

import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.npc.WanderingTraderSpawner;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.CustomSpawner;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.PatrolSpawner;

/** Things that a player does in a screen, and timers that would take too long, as commands of a scenario. */
final class ModActions {
	/** For example "weft-testkit keep-chunk minecraft:overworld PLAYER 100 64 200": this chunk loader belongs to the player and keeps its chunk. */
	private static final String KEEP_CHUNK = "weft-testkit keep-chunk ";
	/** Puts on what the player holds in the main hand. */
	private static final String WEAR_BACKPACK = "weft-testkit wear-backpack ";
	/** For example "weft-testkit trader-in 5": in the fifth tick from now the wandering trader may come, and a patrol in the same way. */
	private static final String TRADER_IN = "weft-testkit trader-in ";
	private static final String PATROL_IN = "weft-testkit patrol-in ";
	/** For example "weft-testkit put PLAYER 3": takes what the player holds in the hand to slot 3 of the open screen, or only to the "cursor". */
	private static final String PUT = "weft-testkit put ";
	private static final String CHUNK_LOADERS = "com.supermartijn642.chunkloaders.capability.";
	private static final String BACKPACKS = "com.tiviacz.travelersbackpack.common.ServerActions";

	private ModActions() {
	}

	/** Returns false if this is an ordinary command. */
	static boolean run(MinecraftServer server, String command) throws ReflectiveOperationException {
		if (command.startsWith(KEEP_CHUNK)) {
			keepChunk(server, command.substring(KEEP_CHUNK.length()).split(" "));
		} else if (command.startsWith(WEAR_BACKPACK)) {
			Player player = server.getPlayerList().getPlayerByName(command.substring(WEAR_BACKPACK.length()));
			Class.forName(BACKPACKS).getMethod("equipBackpack", Player.class, boolean.class).invoke(null, player, true);
		} else if (command.startsWith(TRADER_IN) || command.startsWith(PATROL_IN)) {
			for (CustomSpawner visitors : server.overworld().customSpawners) {
				if (visitors instanceof WanderingTraderSpawner trader && command.startsWith(TRADER_IN)) {
					trader.tickDelay = Integer.parseInt(command.substring(TRADER_IN.length()));
					trader.spawnDelay = 0;
				} else if (visitors instanceof PatrolSpawner patrol && command.startsWith(PATROL_IN)) {
					patrol.nextTick = Integer.parseInt(command.substring(PATROL_IN.length()));
				}
			}
		} else if (command.startsWith(PUT)) {
			String[] words = command.substring(PUT.length()).split(" ");
			put(server.getPlayerList().getPlayerByName(words[0]), words[1]);
		} else {
			return false;
		}

		return true;
	}

	private static void put(Player player, String slot) {
		AbstractContainerMenu menu = player.containerMenu;
		menu.clicked(menu.findSlot(player.getInventory(), player.getInventory().getSelectedSlot()).orElseThrow(), 0, ClickType.PICKUP, player);

		if (!slot.equals("cursor")) {
			menu.clicked(Integer.parseInt(slot), 0, ClickType.PICKUP, player);
		}
	}

	private static void keepChunk(MinecraftServer server, String[] words) throws ReflectiveOperationException {
		ServerLevel level = Areas.level(server, words[0]);
		Player player = server.getPlayerList().getPlayerByName(words[1]);
		BlockPos pos = new BlockPos(Integer.parseInt(words[2]), Integer.parseInt(words[3]), Integer.parseInt(words[4]));
		BlockState loader = level.getBlockState(pos);
		loader.getBlock().setPlacedBy(level, pos, loader, player, ItemStack.EMPTY); // as if the player had placed it
		Object land = Class.forName(CHUNK_LOADERS + "ChunkLoadingCapability").getMethod("get", Level.class).invoke(null, level);
		Class<?> type = Class.forName(CHUNK_LOADERS + "ServerChunkLoadingCapability");
		type.getMethod("startLoadingChunk", UUID.class, ChunkPos.class).invoke(land, player.getUUID(), new ChunkPos(pos));
	}
}
