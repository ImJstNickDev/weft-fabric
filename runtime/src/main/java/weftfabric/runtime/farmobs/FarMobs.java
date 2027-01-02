/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.farmobs;

import org.jetbrains.annotations.Nullable;
import weftfabric.launch.Features;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.Chicken;
import net.minecraft.world.entity.animal.Turtle;
import net.minecraft.world.entity.animal.frog.Frog;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.entity.animal.horse.Llama;
import net.minecraft.world.entity.animal.sheep.Sheep;
import net.minecraft.world.entity.monster.AbstractSkeleton;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.entity.monster.Skeleton;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.monster.ZombieVillager;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.FluidState;

/**
 * Mobs of the Overworld that are far from every player sleep: they only get older, and a full turn in every 20th tick. This is the one
 * feature that changes the game on purpose. Height does not count, so whoever waits above his farm keeps it at work.
 *
 * <p>The rule comes from the activation range of Paper, which Weft has as well (weft/entity/Activation.java, GPL-3.0). Here a mob asks for
 * itself when its turn comes.
 */
public final class FarMobs {
	private static final String FEATURE = "far-mobs";
	public static final boolean ON = Features.isOn(FEATURE);
	private static final double RANGE = Integer.getInteger("weftfabric.far-mobs.range", 32);

	private static final int AWAKE = 20;
	private static final int AWAKE_AFTER_MOVE = 100;

	private final Places players = new Places(RANGE);
	private boolean active;

	/** Every mob. */
	public interface Sleeper {
		/** Null if it never sleeps. */
		@Nullable Sleep weft$sleep();
	}

	/** Before the first turn of a tick. */
	public void start(ServerLevel level) {
		active = level.dimension() == Level.OVERWORLD;
		players.clear();

		for (ServerPlayer player : level.players()) {
			if (!player.isSpectator()) players.add(player.getX(), player.getZ());
		}
	}

	/** Null for everything that always gets its turn. */
	public @Nullable Sleep sleepOf(Entity entity) {
		return active && entity instanceof Sleeper sleeper ? sleeper.weft$sleep() : null;
	}

	/** Whether the turn of this mob is a short one. */
	public boolean sleeps(Mob mob, Sleep sleep) {
		int tick = mob.tickCount;
		boolean full = Sleep.isFullTurn(tick, mob.getId());

		if (sleep.mayFallAsleep(tick) && players.isFar(mob.getX(), mob.getZ())) {
			int awake = disturbed(mob, sleep);
			if (awake == 0 && (full || !sleep.asleep)) awake = busy(mob);

			sleep.asleep = awake == 0;
			if (awake > 0) sleep.stayAwake(tick, awake);
		} else {
			sleep.asleep = false;
		}

		if (sleep.asleep && !full && !isDue(mob)) return true;

		sleep.startTurn(mob);
		return false;
	}

	/** What keeps a mob awake and is asked on every tick, so only fields are read. Returns for how many ticks. */
	private static int disturbed(Mob mob, Sleep sleep) {
		if (sleep.isMoved(mob.position(), mob.getDeltaMovement())) return AWAKE_AFTER_MOVE;

		return mob.hurtTime > 0 || mob.invulnerableTime > 0 || mob.deathTime > 0 || mob.getTarget() != null || mob.isPassenger() || mob.isVehicle()
				|| mob.getLeashData() != null ? AWAKE : 0;
	}

	/** The same for what is only asked in every 20th tick and before it falls asleep. */
	private static int busy(Mob mob) {
		if (isInCurrent(mob)) return AWAKE_AFTER_MOVE;

		return mob.getRemainingFireTicks() > 0 || mob.getTicksFrozen() > 0 || mob.isInPowderSnow || mob.getAirSupply() < mob.getMaxAirSupply()
				|| mob.portalProcess != null || mob.isOnPortalCooldown() || !mob.getActiveEffects().isEmpty() || mob.hasCustomName() || mob.onClimbable()
				|| isTamed(mob) || isChanging(mob) || isInSun(mob) ? AWAKE : 0;
	}

	private static boolean isInCurrent(Mob mob) {
		BlockPos pos = mob.blockPosition();
		FluidState fluid = mob.level().getFluidState(pos);
		return !fluid.isEmpty() && (fluid.getFlow(mob.level(), pos).lengthSqr() > 0.0 || mob.level().getBlockState(pos).is(Blocks.BUBBLE_COLUMN));
	}

	private static boolean isTamed(Mob mob) {
		return mob instanceof TamableAnimal animal && animal.isTame() || mob instanceof AbstractHorse horse && horse.isTamed();
	}

	/** Something is under way that ends with another mob, a young one, an explosion or an item. A sheep without wool wants to eat. */
	private static boolean isChanging(Mob mob) {
		return mob instanceof Animal animal && animal.isInLove()
				|| mob instanceof Sheep sheep && sheep.isSheared()
				|| mob instanceof Turtle turtle && (turtle.hasEgg() || turtle.isLayingEgg())
				|| mob instanceof Frog frog && frog.getBrain().hasMemoryValue(MemoryModuleType.IS_PREGNANT)
				|| mob instanceof Llama llama && llama.inCaravan()
				|| mob instanceof Creeper creeper && (creeper.isIgnited() || creeper.getSwelling(1.0F) > 0.0F)
				|| mob instanceof Zombie zombie && zombie.isUnderWaterConverting()
				|| mob instanceof ZombieVillager villager && villager.isConverting()
				|| mob instanceof Skeleton skeleton && skeleton.isFreezeConverting();
	}

	/** The undead have to burn in the morning as always, or they fill the limit of monsters. As in {@code Mob.isSunBurnTick}, without the dice. */
	private static boolean isInSun(Mob mob) {
		return (mob instanceof AbstractSkeleton || mob instanceof Zombie && !(mob instanceof Husk))
				&& mob.level().isBrightOutside() && !mob.isInWaterOrRain() && mob.getLightLevelDependentMagicValue() > 0.5F
				&& mob.level().canSeeSky(BlockPos.containing(mob.getX(), mob.getEyeY(), mob.getZ()));
	}

	/** A young one grows up now, or an egg comes: the game does that itself. */
	private static boolean isDue(Mob mob) {
		return mob instanceof AgeableMob ageable && ageable.getAge() == -1 || mob instanceof Chicken chicken && chicken.eggTime <= 1;
	}

	/** Everything that goes on in the sleep, as fast as in a full turn. */
	public static void shortTurn(Mob mob, Sleep sleep) {
		mob.tickCount++;
		mob.setNoActionTime(mob.getNoActionTime() + sleep.idlePerTick());
		if (!(mob instanceof AgeableMob ageable)) return;

		int age = ageable.getAge();
		if (age != 0) ageable.setAge(age < 0 ? age + 1 : age - 1);
		if (mob instanceof Chicken chicken && age >= 0 && !chicken.isChickenJockey()) chicken.eggTime--;
	}

	/** One line for {@code /weft}. */
	public static String report(ServerLevel level) {
		if (!ON) return "Mobs far from all players: " + FEATURE + " is off.";

		int mobs = 0;
		int asleep = 0;

		for (Entity entity : level.getAllEntities()) {
			if (!(entity instanceof Sleeper sleeper) || !level.isPositionEntityTicking(entity.blockPosition())) continue;

			mobs++;
			if (sleeper.weft$sleep() != null && sleeper.weft$sleep().isAsleep()) asleep++;
		}

		return "Mobs far from all players: " + asleep + " of " + mobs + " in the Overworld are asleep.";
	}
}
