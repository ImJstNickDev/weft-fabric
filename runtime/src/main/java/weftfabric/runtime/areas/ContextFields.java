/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.areas;

import java.util.concurrent.atomic.AtomicInteger;

import weftfabric.runtime.mixin.areas.ContextEntityAccessor;
import weftfabric.runtime.mixin.areas.ContextLevelAccessor;
import weftfabric.runtime.mixin.areas.ContextNavigationAccessor;
import weftfabric.runtime.mixin.areas.ContextSensorAccessor;
import weftfabric.runtime.mixin.areas.ContextUpdaterAccessor;
import weftfabric.runtime.mixin.areas.ContextWireAccessor;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.targeting.TargetingConditions;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.RedStoneWireBlock;
import net.minecraft.world.level.redstone.CollectingNeighborUpdater;

/**
 * Fields of the game that exist once, and that every area needs for itself while one of its turns runs. All code of the game and
 * of mods comes here instead of using the field, see the classes {@code Context…Shared} in {@code mixin/areas}. Without an area
 * the real field answers.
 */
public final class ContextFields {
	private ContextFields() { }

	private static ContextLevelAccessor real(Level level) {
		return (ContextLevelAccessor) level;
	}

	/** From this number come the places of random ticks. */
	public static int randValue(Level level) {
		Here here = Here.in(level);
		return here == null ? real(level).weft$randValue() : here.randValue();
	}

	public static void setRandValue(Level level, int value) {
		Here here = Here.in(level);

		if (here == null) {
			setRealRandValue(level, value);
		} else {
			here.setRandValue(value);
		}
	}

	static void setRealRandValue(Level level, int value) {
		real(level).weft$setRandValue(value);
	}

	/** The queue of block updates. In a late call this is the one of the turn, which goes on with it afterwards. */
	public static CollectingNeighborUpdater neighborUpdater(Level level) {
		Here here = Here.in(level);
		CollectingNeighborUpdater ofLevel = real(level).weft$neighborUpdater();
		// with the rule instantBlockUpdaterReintroduced of Carpet TIS Addition it is another one, which has no queue
		if (here == null || ofLevel.getClass() != CollectingNeighborUpdater.class) return ofLevel;

		ContextUpdaterAccessor settings = (ContextUpdaterAccessor) ofLevel;
		return here.neighborUpdater(settings.weft$limit(), settings.weft$debugListener());
	}

	/** Called by the constructor, and by that rule at rest. */
	public static void setNeighborUpdater(Level level, CollectingNeighborUpdater updater) {
		real(level).weft$setNeighborUpdater(updater);
	}

	/** The number of the next scheduled tick. */
	public static long subTickCount(Level level) {
		Here here = Here.in(level);
		return here == null || here.isAtRest() ? real(level).weft$subTickCount() : here.subTick;
	}

	public static void setSubTickCount(Level level, long count) {
		Here here = Here.in(level);

		if (here == null || here.isAtRest()) {
			real(level).weft$setSubTickCount(count);
		} else {
			here.subTick = count;
		}
	}

	/** Whether a block change just asks mobs for new ways. */
	public static boolean isUpdatingNavigations(ServerLevel level) {
		Here here = Here.in(level);
		return here == null ? ((ContextNavigationAccessor) level).weft$isUpdatingNavigations() : here.isUpdatingNavigations;
	}

	public static void setUpdatingNavigations(ServerLevel level, boolean isUpdating) {
		Here here = Here.in(level);

		if (here == null) {
			((ContextNavigationAccessor) level).weft$setUpdatingNavigations(isUpdating);
		} else {
			here.isUpdatingNavigations = isUpdating;
		}
	}

	/** Redstone dust gives no power for the moment in which it asks its neighbours for theirs. Every kind of dust has its own switch. */
	public static boolean givesPower(RedStoneWireBlock wire) {
		Here here = Here.get();
		return here == null ? ((ContextWireAccessor) wire).weft$givesPower() : !here.silentWires.contains(wire);
	}

	public static void setGivesPower(RedStoneWireBlock wire, boolean givesPower) {
		Here here = Here.get();

		if (here == null) {
			((ContextWireAccessor) wire).weft$setGivesPower(givesPower);
		} else if (givesPower) {
			here.silentWires.remove(wire);
		} else {
			here.silentWires.add(wire);
		}
	}

	/** Gives every new entity its number. */
	public static AtomicInteger entityCounter() {
		Here here = Here.get();
		AtomicInteger ofServer = ContextEntityAccessor.weft$counter();
		return here == null ? ofServer : here.entityNumbers.next(ofServer);
	}

	public static TargetingConditions targets() {
		return own(0, ContextSensorAccessor.weft$targets());
	}

	public static TargetingConditions invisibleTargets() {
		return own(1, ContextSensorAccessor.weft$invisibleTargets());
	}

	public static TargetingConditions attackTargets() {
		return own(2, ContextSensorAccessor.weft$attackTargets());
	}

	public static TargetingConditions invisibleAttackTargets() {
		return own(3, ContextSensorAccessor.weft$invisibleAttackTargets());
	}

	public static TargetingConditions hiddenAttackTargets() {
		return own(4, ContextSensorAccessor.weft$hiddenAttackTargets());
	}

	public static TargetingConditions invisibleHiddenAttackTargets() {
		return own(5, ContextSensorAccessor.weft$invisibleHiddenAttackTargets());
	}

	/** What a mob can notice. The senses of every mob put the range of this mob into it, and its other thoughts use it later. */
	private static TargetingConditions own(int number, TargetingConditions ofServer) {
		Here here = Here.get();
		return here == null ? ofServer : here.targets(number, ofServer);
	}
}
