/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.quiet;

import java.util.Objects;

import org.jetbrains.annotations.Nullable;

import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerEntity;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.vehicle.AbstractMinecart;
import net.minecraft.world.entity.vehicle.NewMinecartBehavior;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.phys.Vec3;

/**
 * What an entity looked like when the game last compared it with what the players know.
 *
 * <p>The idea is from Weft (weft/net/IdleTracking.java, GPL-3.0).
 */
public final class LastLook {
	private final Entity entity;
	private final ServerEntity sender;
	private final Calls calls;
	private @Nullable Object passengers;

	/** Where it was in the last tick. The position is a new object after every change. */
	private @Nullable Vec3 lastPlace;
	private long chunk;

	/** Null if the next comparison sends something in any case. */
	private @Nullable Vec3 comparedPlace;
	private @Nullable Vec3 movement;
	private float yRot;
	private float xRot;
	private float headRot;
	private boolean onGround;

	/** Only in verify mode, while the tracker runs: nothing should be sent. */
	boolean isQuiet;

	public LastLook(Entity entity, ServerEntity sender, int interval) {
		this.entity = entity;
		this.sender = sender;
		calls = new Calls(interval);
	}

	/** Returns whether the game has to look at the entity in this tick. If not, this tick counts as done. */
	boolean isNeeded(SectionPos lastSection, ChunkMap level, boolean isOnlyPrediction) {
		boolean isInNewSection = false;
		Vec3 place = entity.position();

		if (place != lastPlace) {
			lastPlace = place;
			chunk = entity.chunkPosition().toLong();
			isInNewSection = !SectionPos.of(entity).equals(lastSection);
		}

		if (!isInNewSection && !level.getDistanceManager().inEntityTickingRange(chunk)) return false;
		boolean isNeeded = isInNewSection || hasNews();

		if (isNeeded || isOnlyPrediction) {
			if (calls.isComparison() || entity.hasImpulse || entity.getEntityData().isDirty()) remember();
			passengers = entity.getPassengers();
			calls.make((SentCounters) sender);
		} else {
			calls.leaveOut();
		}

		return isNeeded;
	}

	/** Whether ServerEntity.sendChanges would do more than count. */
	private boolean hasNews() {
		if (entity.hasImpulse || entity.hurtMarked || entity.getPassengers() != passengers || entity.getEntityData().isDirty()) return true;
		if (entity instanceof ServerPlayer) return true; // mods send more about them
		if (entity instanceof ItemFrame frame && calls.isForMaps() && frame.getItem().getItem() instanceof MapItem) return true;
		return calls.isComparison() && (calls.isFull() || !looksTheSame());
	}

	private boolean looksTheSame() {
		return entity.position() == comparedPlace
				&& entity.getYRot() == yRot && entity.getXRot() == xRot && entity.getYHeadRot() == headRot
				&& entity.onGround() == onGround
				&& !entity.isPassenger()
				&& !entity.getRequiresPrecisePosition()
				&& Objects.equals(entity.getDeltaMovement(), movement)
				&& (!(entity instanceof LivingEntity living) || living.getAttributes().getAttributesToSync().isEmpty());
	}

	private void remember() {
		comparedPlace = isAlwaysSent() ? null : entity.position();
		movement = entity.getDeltaMovement();
		yRot = entity.getYRot();
		xRot = entity.getXRot();
		headRot = entity.getYHeadRot();
		onGround = entity.onGround();
	}

	/** After a ride as well, because the first comparison then sends the full position. */
	private boolean isAlwaysSent() {
		return entity.isPassenger() || entity instanceof AbstractArrow
				|| entity instanceof AbstractMinecart minecart && minecart.getBehavior() instanceof NewMinecartBehavior;
	}
}
