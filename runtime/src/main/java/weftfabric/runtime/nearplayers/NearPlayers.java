/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.nearplayers;

import java.util.function.Predicate;

import org.jetbrains.annotations.Nullable;
import weftfabric.launch.Features;
import weftfabric.runtime.Verify;
import weftfabric.runtime.mixin.nearplayers.TargetingConditionsAccessor;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.targeting.TargetingConditions;
import net.minecraft.world.entity.player.Player;

/** Decides which questions for a near player {@link PlayerPlaces} can answer. The limit for targets comes from Weft (weft/entity/Targeting.java, GPL-3.0). */
public final class NearPlayers {
	private static final String FEATURE = "near-players";
	public static final @Nullable Verify VERIFY = Features.isVerified(FEATURE) ? Verify.of(FEATURE) : null;
	public static final Predicate<Entity> ALIVE = player -> EntitySelector.NO_SPECTATORS.test(player) && EntitySelector.LIVING_ENTITY_STILL_ALIVE.test(player);
	public static final double UNLIMITED = -1.0;

	/** A level. */
	public interface Holder {
		PlayerPlaces<ServerPlayer> weft$playerPlaces();
	}

	private NearPlayers() { }

	/** A condition of a mod may do more than read, so it has to see everybody. */
	public static boolean onlyReads(@Nullable Predicate<Entity> condition) {
		return condition == null || condition == EntitySelector.NO_SPECTATORS || condition == EntitySelector.NO_CREATIVE_OR_SPECTATOR;
	}

	/**
	 * The square of the distance beyond which nobody can be a target, or {@link #UNLIMITED}. The game looks at the distance
	 * near the end, but all its checks have to pass and those before only read. Who is hard to see has to be even nearer.
	 */
	public static double mostSquared(TargetingConditions conditions, @Nullable LivingEntity source) {
		TargetingConditionsAccessor parts = (TargetingConditionsAccessor) conditions;
		if (!(parts.weft$range() > 0.0) || !isVanilla(source) || parts.weft$selector() != null && !isVanilla(parts.weft$selector())) return UNLIMITED;

		double most = Math.max(parts.weft$range(), 2.0);
		return most * most;
	}

	private static boolean isVanilla(@Nullable Object object) {
		return object != null && object.getClass().getName().startsWith("net.minecraft.");
	}

	/** Returns {@code original}. */
	public static <T extends LivingEntity> @Nullable T compare(@Nullable T original, @Nullable Player ours, Object question) {
		VERIFY.compare(true, original == ours, () -> "the nearest player is " + original + ", not " + ours + ": " + question);
		return original;
	}
}
