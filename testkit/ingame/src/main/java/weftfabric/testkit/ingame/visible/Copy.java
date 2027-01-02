/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.ingame.visible;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import com.mojang.authlib.GameProfile;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.ints.IntList;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.ints.IntSet;
import weftfabric.runtime.watched.Watched;
import weftfabric.runtime.watched.WatchedLevel;

import net.minecraft.core.BlockPos;
import net.minecraft.network.DisconnectionDetails;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.ServerboundClientInformationPacket;
import net.minecraft.network.protocol.game.ServerboundAcceptTeleportationPacket;
import net.minecraft.network.protocol.game.ServerboundChunkBatchReceivedPacket;
import net.minecraft.network.protocol.game.ServerboundClientCommandPacket;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ParticleStatus;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.ChatVisiblity;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.storage.LevelData;
import net.minecraft.world.phys.Vec3;

/**
 * One of two worlds in which the same happens: two levels, the players and what they can see. What a client does goes
 * through the code that handles its packets.
 */
final class Copy {
	static final int FIRST_PLAYER = 400_000;

	final List<ServerLevel> levels;
	final Client[] clients;
	final Int2ObjectMap<Entity> entities = new Int2ObjectOpenHashMap<>();
	final String name;
	private final MinecraftServer server;

	Copy(MinecraftServer server, String name, List<ServerLevel> levels, int players) {
		this.server = server;
		this.name = name;
		this.levels = levels;
		clients = new Client[players];
	}

	// what clients do

	void join(int number, int level, Vec3 place, int viewDistance) {
		UUID id = UUID.nameUUIDFromBytes((name + number).getBytes(StandardCharsets.UTF_8));
		GameProfile profile = new GameProfile(id, name + number);
		Client client = clients[number] = new Client();
		client.player = new ServerPlayer(server, levels.get(level), profile, options(viewDistance));
		client.player.setId(FIRST_PLAYER + number);
		client.player.setPos(place);
		server.getPlayerList().placeNewPlayer(client, client.player, new CommonListenerCookie(profile, 0, client.player.clientInformation(), false));
	}

	void leave(int number) {
		connection(number).onDisconnect(new DisconnectionDetails(Component.literal("leaves")));
		clients[number] = null;
	}

	/** Answers the last teleport and walks, or only turns the head if the place is the old one. */
	void walk(int number, Vec3 place, float yaw) {
		Client client = clients[number];
		ServerGamePacketListenerImpl connection = connection(number);
		if (!client.player.hasClientLoaded()) connection.handleAcceptPlayerLoad(new ServerboundPlayerLoadedPacket());
		if (client.teleport != 0) connection.handleAcceptTeleportPacket(new ServerboundAcceptTeleportationPacket(client.teleport));
		client.teleport = 0;
		connection.resetPosition(); // what the tick of a connection does
		connection.handleMovePlayer(new ServerboundMovePlayerPacket.PosRot(place, yaw, 0, false, false));
	}

	void setOptions(int number, int viewDistance) {
		connection(number).handleClientInformation(new ServerboundClientInformationPacket(options(viewDistance)));
	}

	void acknowledgeChunks(int number, float rate) {
		Client client = clients[number];
		if (client.chunkBatches == 0) return;
		client.chunkBatches--;
		connection(number).handleChunkBatchReceived(new ServerboundChunkBatchReceivedPacket(rate));
	}

	void respawn(int number, int level, Vec3 place) {
		Client client = clients[number];
		LevelData.RespawnData position = LevelData.RespawnData.of(levels.get(level).dimension(), BlockPos.containing(place), 0, 0);
		client.player.setRespawnPosition(new ServerPlayer.RespawnConfig(position, true), false);
		ServerGamePacketListenerImpl connection = connection(number);
		connection.handleClientCommand(new ServerboundClientCommandPacket(ServerboundClientCommandPacket.Action.PERFORM_RESPAWN));
		client.player = connection.player;
	}

	private static ClientInformation options(int viewDistance) {
		return new ClientInformation("en_us", viewDistance, ChatVisiblity.FULL, true, 0, HumanoidArm.RIGHT, false, true, ParticleStatus.ALL);
	}

	private ServerGamePacketListenerImpl connection(int number) {
		return clients[number].player.connection;
	}

	// what the server does with players

	void push(int number, Vec3 place) {
		clients[number].player.setPos(place);
	}

	void teleport(int number, int level, Vec3 place, boolean endsCamera) {
		clients[number].player.teleportTo(levels.get(level), place.x, place.y, place.z, Set.of(), 0, 0, endsCamera);
	}

	void die(int number, boolean isGone) {
		clients[number].player.setHealth(0);
		if (isGone) clients[number].player.remove(Entity.RemovalReason.KILLED); // after a second
	}

	void setGameMode(int number, GameType mode) {
		clients[number].player.setGameMode(mode);
	}

	void setCamera(int number, int id) {
		clients[number].player.setCamera(find(id));
	}

	void tickPlayer(int number) {
		clients[number].player.tick();
	}

	void sendChunks(int number) {
		connection(number).chunkSender.sendNextChunks(clients[number].player);
	}

	void setViewDistance(int distance) {
		server.getPlayerList().setViewDistance(distance);
	}

	/**
	 * Lets the game ask everything once more for those who have moved, as the last step before the tick. Between two ticks only
	 * the last step counts, and the entities may have moved since then.
	 */
	void askAgain(int level, IntList players) {
		ServerLevel where = levels.get(level);

		for (int number : players) {
			ServerPlayer player = clients[number].player;

			try {
				for (var tracked : where.getChunkSource().chunkMap.entityMap.values()) {
					if (tracked.entity == player) {
						tracked.updatePlayers(where.players());
					} else {
						tracked.updatePlayer(player);
					}
				}
			} catch (Errors.Wanted e) {
				// the others have to wait for the next step
			}
		}
	}

	void tick() {
		for (ServerLevel level : levels) level.getChunkSource().chunkMap.tick();
	}

	// everything else

	void spawn(int id, EntityType<?> type, int level, Vec3 place) {
		Entity entity = type.create(levels.get(level), EntitySpawnReason.COMMAND);
		entity.setId(id);
		entity.setUUID(new UUID(id, id));
		entity.setNoGravity(true);
		entity.absSnapTo(place.x, place.y, place.z, 0, 0);
		entities.put(id, entity);
		levels.get(level).addFreshEntity(entity);
	}

	void remove(int id, Entity.RemovalReason reason) {
		entities.remove(id).remove(reason);
	}

	/** Moves whatever carries it, and all that it carries. */
	void move(int id, Vec3 place) {
		Entity vehicle = find(id).getRootVehicle();
		vehicle.setPos(place);
		carry(vehicle);
	}

	private static void carry(Entity vehicle) {
		for (Entity rider : vehicle.getPassengers()) {
			vehicle.positionRider(rider);
			carry(rider);
		}
	}

	void ride(int id, int vehicle) {
		find(id).startRiding(find(vehicle), true, true);
	}

	void stand(int id) {
		find(id).stopRiding();
	}

	/** Players have numbers as well. */
	Entity find(int id) {
		int number = id - FIRST_PLAYER;
		return number >= 0 && number < clients.length ? clients[number].player : entities.get(id);
	}

	int levelOf(Entity entity) {
		return levels.indexOf(entity.level());
	}

	/** Returns from how many blocks away the player can see it, 0 if nobody can. */
	int range(int id, int number) {
		ServerPlayer player = clients[number].player;
		ChunkMap level = player.level().getChunkSource().chunkMap;
		Watched watched = (Watched) (Object) level.entityMap.get(id);
		return watched == null ? 0 : Math.min(watched.weft$range(), 16 * ((WatchedLevel) level).weft$viewDistance(player));
	}

	/** Returns what the server believes that the player sees. */
	IntSet seenBy(int number) {
		IntSet ret = new IntOpenHashSet();

		for (ServerLevel level : levels) {
			level.getChunkSource().chunkMap.entityMap.values().forEach(tracked -> {
				if (tracked.seenBy.contains(connection(number))) ret.add(tracked.entity.getId());
			});
		}

		return ret;
	}
}
