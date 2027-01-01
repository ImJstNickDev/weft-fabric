/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.watched;

import java.util.List;

import it.unimi.dsi.fastutil.objects.ObjectCollection;
import it.unimi.dsi.fastutil.objects.ReferenceOpenHashSet;
import org.jetbrains.annotations.Nullable;
import weftfabric.launch.Features;
import weftfabric.runtime.Verify;

import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;

/**
 * Each packet about a movement, even if only the head has turned, makes the game ask every entity of the level whether
 * the player sees it now. Only those whose answer has changed do anything then.
 */
public final class Watching {
	private static final String FEATURE = "watched-entities";
	private static final @Nullable Verify VERIFY = Features.isVerified(FEATURE) ? Verify.of(FEATURE) : null;

	private Watching() { }

	/**
	 * Returns the entities that the game has to ask, in its order.
	 *
	 * @param own what the game keeps for the player itself, because others can appear or disappear for them as well
	 * @param all every entity of the level that can be seen
	 */
	public static ObjectCollection<?> choose(ChunkMap level, ServerPlayer player, @Nullable Watched own, List<ServerPlayer> players, ObjectCollection<?> all) {
		PlayerView view = new PlayerView(level, player);
		int width = 2 * view.distance() + 3;
		if (VERIFY == null && all.size() < width * width) return all; // fewer than chunks around the player
		WatchedEntities entities = ((WatchedLevel) level).weft$watchedEntities();
		ReferenceOpenHashSet<Watched> found = entities.findChanges(view, all);
		if (own != null && players.stream().anyMatch(other -> new PlayerView(level, other).isWrongAbout(own))) found.add(own);
		if (VERIFY == null) return WatchedEntities.inOrder(found, all);
		entities.startNoting(found);
		return all;
	}

	/** Called when the game has asked all entities that {@link #choose} returned. */
	public static void check(ChunkMap level, ServerPlayer player, ObjectCollection<?> all) {
		if (VERIFY == null) return;
		WatchedEntities entities = ((WatchedLevel) level).weft$watchedEntities();
		VERIFY.compare(true, entities.isAsExpected(), () -> entities.describe() + " for the player " + player.getId());

		for (Object object : all) {
			Watched watched = (Watched) object;
			Entity entity = watched.weft$entity();
			if (watched.weft$chunk() != entity.chunkPosition().toLong()) VERIFY.report(() -> entity + " is kept in the wrong chunk");
		}
	}
}
