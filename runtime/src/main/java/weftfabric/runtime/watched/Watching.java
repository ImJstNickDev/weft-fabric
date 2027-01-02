/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.watched;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import com.mojang.logging.LogUtils;
import it.unimi.dsi.fastutil.objects.ObjectCollection;
import it.unimi.dsi.fastutil.objects.ObjectLists;
import it.unimi.dsi.fastutil.objects.ReferenceOpenHashSet;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import weftfabric.launch.Features;
import weftfabric.runtime.Verify;
import weftfabric.runtime.mixin.watched.TrackedEntityInvoker;

import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;

/**
 * Each packet about a movement, even if only the head has turned, makes the game ask every entity of the level whether
 * the player sees it now. Here a player only looks around once per tick, before the entities send what has changed, and
 * only those that appear or disappear are asked.
 */
public final class Watching {
	private static final Logger LOGGER = LogUtils.getLogger();
	private static final String FEATURE = "watched-entities";
	private static final @Nullable Verify VERIFY = Features.isVerified(FEATURE) ? Verify.of(FEATURE) : null;

	private Watching() { }

	/**
	 * Called for each step. Returns the entities that the game has to ask at once.
	 *
	 * @param all every entity of the level that can be seen
	 */
	public static ObjectCollection<?> step(ChunkMap level, ServerPlayer player, ObjectCollection<?> all) {
		if (player.getCamera() == player) {
			((WatchedLevel) level).weft$watchedEntities().noteStep(player);
		} else {
			look(level, List.of(player)); // the next packet says through whose eyes it looks, and the client must know them
		}

		return ObjectLists.emptyList();
	}

	/** Called at the start of the tick of a level. */
	public static void lookAfterSteps(ChunkMap level) {
		ServerPlayer[] moved = ((WatchedLevel) level).weft$watchedEntities().takeMoved();
		if (moved.length == 0) return;
		List<PlayerView> others = others(level, new ReferenceOpenHashSet<>(moved));

		for (ServerPlayer player : moved) {
			try {
				look(level, player, others);
			} catch (RuntimeException e) { // of a mod. The game survives it while it handles a packet, but not here
				LOGGER.error("[weft-fabric] {} cannot see everything until the next step", player, e);
			}
		}
	}

	/** Called for those who have come into another section, with or without a step. Returns the entities that the game has to ask. */
	public static ObjectCollection<?> lookAfterSections(ChunkMap level, List<ServerPlayer> players, ObjectCollection<?> all) {
		look(level, players);
		return ObjectLists.emptyList();
	}

	private static void look(ChunkMap level, List<ServerPlayer> players) {
		List<PlayerView> others = others(level, new ReferenceOpenHashSet<>(players));
		for (ServerPlayer player : players) look(level, player, others);
	}

	/** Returns those who do not look around themselves. In verify mode everybody, because the game asks for everybody. */
	private static List<PlayerView> others(ChunkMap level, Set<ServerPlayer> moved) {
		List<PlayerView> ret = new ArrayList<>();

		for (ServerPlayer player : moved.iterator().next().level().players()) {
			if (VERIFY != null || !moved.contains(player)) ret.add(new PlayerView(level, player));
		}

		return ret;
	}

	private static void look(ChunkMap level, ServerPlayer player, List<PlayerView> others) {
		WatchedLevel watchedLevel = (WatchedLevel) level;
		ObjectCollection<?> all = watchedLevel.weft$tracked().values();
		List<Watched> found = watchedLevel.weft$watchedEntities().findChanges(new PlayerView(level, player), all);
		Watched own = (Watched) watchedLevel.weft$tracked().get(player.getId());

		if (VERIFY != null) {
			if (own != null && others.stream().anyMatch(other -> other.isWrongAbout(own))) found.add(own);
			askAll(watchedLevel.weft$watchedEntities(), player, found, all);
			return;
		}

		for (Watched watched : found) ((TrackedEntityInvoker) watched).weft$updatePlayer(player);
		if (own == null) return;

		for (PlayerView other : others) {
			if (other.isWrongAbout(own)) ((TrackedEntityInvoker) own).weft$updatePlayer(other.player());
		}
	}

	/** What ChunkMap.move does. Only for verify mode. */
	private static void askAll(WatchedEntities entities, ServerPlayer player, List<Watched> found, ObjectCollection<?> all) {
		entities.startNoting(found);

		for (Object object : all) {
			TrackedEntityInvoker tracked = (TrackedEntityInvoker) object;
			Watched watched = (Watched) object;
			Entity entity = watched.weft$entity();

			if (entity == player) {
				tracked.weft$updatePlayers(player.level().players());
			} else {
				tracked.weft$updatePlayer(player);
			}

			if (watched.weft$chunk() != entity.chunkPosition().toLong()) VERIFY.report(() -> entity + " is kept in the wrong chunk");
		}

		VERIFY.compare(true, entities.isAsExpected(), () -> entities.describe() + " for the player " + player.getId());
	}
}
