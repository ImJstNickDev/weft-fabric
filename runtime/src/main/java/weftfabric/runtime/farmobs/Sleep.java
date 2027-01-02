/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.farmobs;

import org.jetbrains.annotations.Nullable;

import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;

/** What a mob that may sleep knows about its last full turn. */
public final class Sleep {
	/** A full turn so often, as in Paper: then it notices what nobody tells it, such as a trapdoor that has opened under it. */
	static final int PAUSE = 20;

	private final Kind kind;
	private int awakeUntil;
	boolean asleep;

	private @Nullable Vec3 position;
	private @Nullable Vec3 movement;
	private boolean onItsWay;
	private int idleBefore;
	private int idle;

	Sleep(Kind kind) {
		this.kind = kind;
	}

	/** The place for it in a new mob, or null if it never sleeps. */
	public static @Nullable Sleep of(Class<?> type) {
		Kind kind = Kind.of(type);
		return kind == null ? null : new Sleep(kind);
	}

	public boolean isAsleep() {
		return asleep;
	}

	boolean mayFallAsleep(int tick) {
		return tick >= awakeUntil;
	}

	void stayAwake(int tick, int ticks) {
		awakeUntil = tick + ticks;
	}

	/** Goals only begin in every second turn, and the turn that comes now has to be one of those. */
	static boolean isFullTurn(int tick, int id) {
		return Math.floorMod(tick + 1 + id, PAUSE) == 0;
	}

	/** True if somebody has moved or pushed it since its last turn, if it has not stopped yet, and if it is new in the world. */
	boolean isMoved(Vec3 position, Vec3 movement) {
		return position != this.position || movement != this.movement || onItsWay;
	}

	void startTurn(Mob mob) {
		idleBefore = mob.getNoActionTime();
	}

	public void endTurn(Mob mob) {
		position = mob.position();
		movement = mob.getDeltaMovement();
		onItsWay = kind.isOnItsWay(mob.isInWater(), mob.onGround(), movement.horizontalDistanceSqr());
		noteIdle(mob.getNoActionTime() - idleBefore);
	}

	/** In bright light monsters count 3 per tick, and some mods do not let a mob count at all. Less than before means that it was hurt. */
	void noteIdle(int counted) {
		if (counted >= 0) idle = counted;
	}

	int idlePerTick() {
		return idle;
	}
}
