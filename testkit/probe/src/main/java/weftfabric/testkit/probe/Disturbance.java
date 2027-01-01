/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.probe;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;
import java.util.stream.StreamSupport;

import it.unimi.dsi.fastutil.objects.ObjectLinkedOpenHashSet;
import org.jetbrains.annotations.Nullable;

import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.PlayerAdvancements;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.Container;
import net.minecraft.world.RandomizableContainer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockEventData;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.storage.ServerLevelData;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.ScoreHolder;
import net.minecraft.world.scores.Scoreboard;
import net.minecraft.world.ticks.ScheduledTick;
import net.minecraft.world.ticks.TickPriority;

/** Changes one tiny thing at the first possible tick from the given one on: the test kit has to find it. */
final class Disturbance {
	private static final String MARK = "weft-testkit";
	/** The kind of change that waits for its moment within this tick. */
	@Nullable
	private static String waiting;
	private static boolean done;

	private Disturbance() {
	}

	/** Returns true if the change was made in this tick. */
	static boolean apply(MinecraftServer server, Scenario.Change change, int tick) {
		if (tick < change.tick() || done) {
			return false;
		}

		ServerLevel level = server.overworld();

		done = switch (change.kind()) {
		case "random" -> {
			level.random.nextInt();
			yield true;
		}
		case "item" -> addItem(containers(level));
		case "slot" -> swapSlots(containers(level));
		case "inventory" -> swapSlots(List.of(player(server).getInventory()));
		case "entity" -> {
			Entity entity = entity(level);
			entity.setPos(entity.getX() + 1 / 4096.0, entity.getY(), entity.getZ());
			yield true;
		}
		case "entity data" -> entity(level).addTag(MARK);
		case "section" -> writeSection(level, tick / Scenario.CURRENT.fullEvery);
		case "weather" -> {
			ServerLevelData data = (ServerLevelData) level.getLevelData();
			data.setRainTime(data.getRainTime() + 1);
			yield true;
		}
		case "score" -> addPoint(server.getScoreboard());
		case "storage" -> {
			server.getCommandStorage().get(server.getCommandStorage().keys().findFirst().orElseThrow()).putBoolean(MARK, true);
			yield true;
		}
		case "award" -> award(server, player(server).getAdvancements());
		case "statistic" -> {
			player(server).awardStat(Stats.JUMP);
			yield true;
		}
		case "scheduled tick", "block event" -> {
			waiting = change.kind();
			yield false;
		}
		default -> throw new IllegalArgumentException("unknown disturbance " + change.kind());
		};

		return done;
	}

	/** Returns true if a change that waited for its moment was made since the last call. */
	static boolean takeLate() {
		boolean made = done && waiting != null;
		waiting = null;
		return made;
	}

	static void blockEvents(ObjectLinkedOpenHashSet<BlockEventData> queue) {
		if ("block event".equals(waiting) && !done && queue.size() > 1) {
			BlockEventData first = queue.removeFirst();
			BlockEventData second = queue.removeFirst();
			queue.addAndMoveToFirst(first);
			queue.addAndMoveToFirst(second);
			done = true;
		}
	}

	static ScheduledTick<?> scheduledTick(ScheduledTick<?> tick) {
		if (!"scheduled tick".equals(waiting) || done) {
			return tick;
		}

		done = true;
		TickPriority other = tick.priority() == TickPriority.NORMAL ? TickPriority.HIGH : TickPriority.NORMAL;
		return new ScheduledTick<>(tick.type(), tick.pos(), tick.triggerTick(), other, tick.subTickOrder());
	}

	private static List<Container> containers(ServerLevel level) {
		List<Container> containers = new ArrayList<>();

		for (LevelChunk chunk : TickState.chunks(level)) {
			for (BlockEntity block : chunk.getBlockEntities().values()) {
				if (block instanceof Container container && !(block instanceof RandomizableContainer chest && chest.getLootTable() != null)) {
					containers.add(container);
				}
			}
		}

		return containers;
	}

	private static boolean addItem(List<Container> containers) {
		for (Container container : containers) {
			for (int slot = 0; slot < container.getContainerSize(); slot++) {
				ItemStack stack = container.getItem(slot);

				if (!stack.isEmpty() && stack.getCount() < stack.getMaxStackSize()) {
					stack.grow(1);
					return true;
				}
			}
		}

		return false;
	}

	private static boolean swapSlots(List<Container> containers) {
		for (Container container : containers) {
			for (int slot = 1; slot < container.getContainerSize(); slot++) {
				ItemStack first = container.getItem(slot - 1);
				ItemStack second = container.getItem(slot);

				if (!ItemStack.matches(first, second)) {
					container.setItem(slot - 1, second);
					container.setItem(slot, first);
					return true;
				}
			}
		}

		return false;
	}

	private static Entity entity(ServerLevel level) {
		return StreamSupport.stream(level.getAllEntities().spliterator(), false)
				.filter(candidate -> candidate.isAlive() && !candidate.isPassenger() && !(candidate instanceof Player))
				.min(Comparator.comparing(Entity::getUUID)).orElseThrow();
	}

	private static ServerPlayer player(MinecraftServer server) {
		return server.getPlayerList().getPlayers().getFirst();
	}

	/** Past everything that watches blocks, in a chunk whose complete data is due with this share. */
	private static boolean writeSection(ServerLevel level, int share) {
		for (LevelChunk chunk : TickState.chunks(level)) {
			if (FullState.isInShare(chunk, share)) {
				chunk.getSection(0).setBlockState(0, 0, 0, Blocks.STONE.defaultBlockState());
				return true;
			}
		}

		return false;
	}

	private static boolean addPoint(Scoreboard scoreboard) {
		for (ScoreHolder holder : scoreboard.getTrackedPlayers()) {
			for (Objective objective : scoreboard.listPlayerScores(holder).keySet()) {
				if (!objective.getCriteria().isReadOnly()) {
					scoreboard.getOrCreatePlayerScore(holder, objective).increment();
					return true;
				}
			}
		}

		return false;
	}

	private static boolean award(MinecraftServer server, PlayerAdvancements advancements) {
		for (AdvancementHolder advancement : server.getAdvancements().getAllAdvancements()) {
			Iterator<String> open = advancements.getOrStartProgress(advancement).getRemainingCriteria().iterator();

			if (open.hasNext()) {
				return advancements.award(advancement, open.next());
			}
		}

		return false;
	}
}
