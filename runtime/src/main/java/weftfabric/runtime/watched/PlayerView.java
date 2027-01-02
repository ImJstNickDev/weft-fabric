/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.watched;

import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.Vec3;

/** Decides as ChunkMap.TrackedEntity.updatePlayer does, but changes nothing. */
final class PlayerView implements Viewer {
	private static final int CHUNK = 16;

	private final ChunkMap level;
	private final ServerPlayer player;
	private final Vec3 position;
	private final int distance;

	PlayerView(ChunkMap level, ServerPlayer player) {
		this.level = level;
		this.player = player;
		position = player.position();
		distance = ((WatchedLevel) level).weft$viewDistance(player);
	}

	ServerPlayer player() {
		return player;
	}

	@Override
	public Object key() {
		return player.connection;
	}

	@Override
	public int chunkX() {
		return player.chunkPosition().x;
	}

	@Override
	public int chunkZ() {
		return player.chunkPosition().z;
	}

	@Override
	public int distance() {
		return distance;
	}

	@Override
	public boolean hasChunk(int x, int z) {
		return level.isChunkTracked(player, x, z);
	}

	@Override
	public boolean sees(Watched watched) {
		return watched.weft$seenBy().contains(player.connection);
	}

	@Override
	public boolean shouldSee(Watched watched) {
		Entity entity = watched.weft$entity();
		if (entity == player) return false; // the game sends nobody its own entity
		Vec3 other = entity.position();
		double x = position.x - other.x;
		double z = position.z - other.z;
		double square = x * x + z * z;
		double range = distance * CHUNK;
		if (square > range * range) return false;
		range = Math.min(watched.weft$range(), range);
		return square <= range * range && entity.broadcastToPlayer(player);
	}

	boolean isWrongAbout(Watched watched) {
		long chunk = watched.weft$chunk();
		return sees(watched) != (hasChunk(ChunkPos.getX(chunk), ChunkPos.getZ(chunk)) && shouldSee(watched));
	}
}
