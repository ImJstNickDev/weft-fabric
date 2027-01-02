/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.probe;

import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import it.unimi.dsi.fastutil.objects.Object2IntMap;

import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.storage.ServerLevelData;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.ScoreHolder;
import net.minecraft.world.scores.Scoreboard;

/** The quick look at the world after every tick: one hash per part, so that a difference points at something. */
public final class TickState {
	/** Minecraft does not define the order in which one tick grants several criteria, so they count as a set. */
	private static final Set<String> AWARDS = ConcurrentHashMap.newKeySet();

	private TickState() {
	}

	public static void awarded(ServerPlayer player, AdvancementHolder advancement, String criterion) {
		AWARDS.add(player.getScoreboardName() + " " + advancement.id() + " " + criterion);
	}

	static String ofLevel(LevelEvents events) {
		ServerLevel level = events.level;
		return new Line()
				.part("blocks", events.blocks.take())
				.part("ticks", events.ticks.take())
				.part("blockEvents", events.blockEvents.take())
				.part("entities", entities(events))
				.part("entityOrder", events.isOneList ? entityOrder(events) : 0)
				.part("items", items(events))
				.part("time", time(events))
				.part("random", events.isOneList ? new Note(events.name, "random", "of the level").add("state", Generators.state(level.random)).add("blocks", level.randValue).value() : 0)
				.toString();
	}

	static String ofServer(MinecraftServer server) {
		return new Line()
				.part("players", players(server))
				.part("awards", awards())
				.part("scoreboard", scoreboard(server.getScoreboard()))
				.part("storage", storage(server))
				.part("random", new Note("server", "random", "without a seed").add("numbers", Turns.draws()).value())
				.toString();
	}

	private static long entities(LevelEvents events) {
		long sum = 0;

		for (Entity entity : events.level.getAllEntities()) {
			Vec3 motion = entity.getDeltaMovement();
			sum += new Note(events.name, "entity", name(entity)).add("uuid", entity.getStringUUID()).add("age", entity.tickCount)
					.add("x", entity.getX()).add("y", entity.getY()).add("z", entity.getZ())
					.add("motionX", motion.x).add("motionY", motion.y).add("motionZ", motion.z)
					.add("yaw", entity.getYRot()).add("pitch", entity.getXRot())
					.add("health", entity instanceof LivingEntity living ? living.getHealth() : 0)
					.add("random", Generators.state(entity.random)).value();
		}

		return sum;
	}

	private static long entityOrder(LevelEvents events) {
		Note note = new Note(events.name, "order", "of entities");
		events.level.entityTickList.forEach(entity -> note.add("then", entity.getId()));
		return note.value();
	}

	private static long items(LevelEvents events) {
		RegistryAccess registries = events.level.registryAccess();
		long sum = 0;

		for (LevelChunk chunk : chunks(events.level)) {
			for (BlockEntity block : chunk.getBlockEntities().values()) {
				if (block instanceof Container container) {
					sum += Items.add(new Note(events.name, "items in", block.getBlockPos().toShortString()), container, registries).value();
				}
			}
		}

		for (Entity entity : events.level.getAllEntities()) {
			if (entity instanceof Container container) {
				sum += Items.add(new Note(events.name, "items in", name(entity)), container, registries).value();
			} else if (entity instanceof ItemEntity item) {
				sum += Items.add(new Note(events.name, "items in", name(entity)), item.getItem(), registries).value();
			}
		}

		return sum;
	}

	private static long time(LevelEvents events) {
		ServerLevel level = events.level;
		ServerLevelData data = (ServerLevelData) level.getLevelData();
		return new Note(events.name, "time", "and weather").add("game", data.getGameTime()).add("day", data.getDayTime())
				.add("raining", data.isRaining()).add("thundering", data.isThundering())
				.add("rainTime", data.getRainTime()).add("thunderTime", data.getThunderTime()).add("clearTime", data.getClearWeatherTime())
				.add("rain", level.getRainLevel(1)).add("thunder", level.getThunderLevel(1)).add("border", level.getWorldBorder().getSize())
				.add("traderDelay", data.getWanderingTraderSpawnDelay()).add("traderChance", data.getWanderingTraderSpawnChance())
				.add("trader", String.valueOf(data.getWanderingTraderId())).value();
	}

	private static long players(MinecraftServer server) {
		Hash hash = new Hash();

		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			Note note = new Note("server", "player", player.getScoreboardName()).add("slot", player.getInventory().getSelectedSlot())
					.add("food", player.getFoodData().getFoodLevel()).add("saturation", player.getFoodData().getSaturationLevel())
					.add("experience", player.totalExperience).add("progress", player.experienceProgress).add("mode", player.gameMode().getName())
					.add("in", player.level().dimension().location().toString());
			hash.add(Items.add(note, player.getInventory(), server.registryAccess()).value());
		}

		return hash.value();
	}

	private static long awards() {
		long sum = 0;

		for (String award : AWARDS) {
			sum += new Note("server", "award", award).value();
		}

		AWARDS.clear();
		return sum;
	}

	private static long scoreboard(Scoreboard scoreboard) {
		long sum = 0;

		for (ScoreHolder holder : scoreboard.getTrackedPlayers()) {
			for (Object2IntMap.Entry<Objective> score : scoreboard.listPlayerScores(holder).object2IntEntrySet()) {
				sum += new Note("server", "score", holder.getScoreboardName() + " " + score.getKey().getName()).add("points", score.getIntValue()).value();
			}
		}

		for (PlayerTeam team : scoreboard.getPlayerTeams()) {
			for (String member : team.getPlayers()) {
				sum += new Note("server", "team", team.getName() + " " + member).value();
			}
		}

		return sum;
	}

	private static long storage(MinecraftServer server) {
		long sum = 0;

		for (ResourceLocation key : server.getCommandStorage().keys().toList()) {
			sum += new Note("server", "storage", key.toString()).add("content", server.getCommandStorage().get(key)).value();
		}

		return sum;
	}

	/** All loaded chunks that take part in the game. */
	static List<LevelChunk> chunks(ServerLevel level) {
		return level.getChunkSource().chunkMap.visibleChunkMap.values().stream()
				.map((ChunkHolder holder) -> holder.getChunkIfPresentUnchecked(ChunkStatus.FULL))
				.filter(LevelChunk.class::isInstance).map(LevelChunk.class::cast).toList();
	}

	static String name(Entity entity) {
		return BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()) + "#" + entity.getId();
	}

	/** The parts of one place with their hashes, for one line of ticks.txt. */
	static final class Line {
		private final StringBuilder text = new StringBuilder();

		Line part(String name, long hash) {
			text.append(' ').append(name).append('=').append(Long.toHexString(hash));
			return this;
		}

		@Override
		public String toString() {
			return text.toString();
		}
	}
}
