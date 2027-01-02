/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.areas;

import java.util.Set;

import net.minecraft.world.entity.AreaEffectCloud;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Marker;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.animal.Bee;
import net.minecraft.world.entity.animal.Dolphin;
import net.minecraft.world.entity.animal.allay.Allay;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Guardian;
import net.minecraft.world.entity.monster.Vex;
import net.minecraft.world.entity.monster.warden.Warden;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.EvokerFangs;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ThrownEnderpearl;
import net.minecraft.world.entity.raid.Raider;
import net.minecraft.world.entity.vehicle.AbstractBoat;
import net.minecraft.world.entity.vehicle.MinecartCommandBlock;
import net.minecraft.world.entity.vehicle.MinecartHopper;
import net.minecraft.world.entity.vehicle.MinecartTNT;

/** Which questions fit an entity. It depends only on its class. */
public enum EntityKind {
	PLAYER,
	/** Nobody has read its code. The whole area has to be alone. */
	UNKNOWN,
	/** Its turn is always alone. */
	ALONE,
	/** A marker. Its turn does nothing at all, but data packs use thousands of them. */
	IDLE,
	/** Only what is asked of everybody: displays, experience orbs, most carts. */
	PLAIN,
	/** An armour stand, for example. */
	LIVING,
	MOB, PET, CREEPER, RAIDER, VILLAGER, DOLPHIN, ALLAY, BEE, VEX,
	/** A mob that hits from afar without sending something. */
	FAR_ATTACKER,
	BOAT, HOPPER_CART, TNT_CART, ITEM, PROJECTILE, PEARL, FALLING_BLOCK, CRYSTAL, TNT, CLOUD, FANGS;

	/** Entities of mods whose code was read and that stay in their area. All others are unknown. */
	private static final Set<String> READ = Set.of(
			"com.tiviacz.travelersbackpack.entity.BackpackItemEntity",
			"fuzs.hoppergadgetry.world.entity.vehicle.MinecartChute",
			"fuzs.hoppergadgetry.world.entity.vehicle.MinecartGratedHopper",
			"fuzs.sealife.world.entity.animal.ElectricRay",
			"fuzs.sealife.world.entity.animal.MantaRay",
			"fuzs.sealife.world.entity.animal.Piranha",
			"fuzs.sealife.world.entity.animal.ShoalingFish",
			"fuzs.sealife.world.entity.animal.SolitaryFish",
			"fuzs.sealife.world.entity.animal.StingRay",
			"fuzs.strawstatues.world.entity.decoration.StrawStatue",
			"net.Pandarix.entity.BombEntity",
			"vectorwing.farmersdelight.common.entity.RottenTomatoEntity");

	private static final ClassValue<EntityKind> KINDS = new ClassValue<>() {
		@Override
		protected EntityKind computeValue(Class<?> type) {
			return find(type);
		}
	};

	public static EntityKind of(Entity entity) {
		return KINDS.get(entity.getClass());
	}

	private static EntityKind find(Class<?> type) {
		if (is(type, Player.class)) return PLAYER;

		boolean isRead = type.getName().startsWith("net.minecraft.") || READ.contains(type.getName());
		if (!isRead) return UNKNOWN;
		if (is(type, MinecartCommandBlock.class) || is(type, LightningBolt.class) || is(type, EnderDragon.class)) return ALONE;
		if (is(type, LivingEntity.class)) return is(type, Mob.class) ? findMob(type) : LIVING;
		if (is(type, Marker.class)) return IDLE;
		if (is(type, ThrownEnderpearl.class)) return PEARL;
		if (is(type, Projectile.class)) return PROJECTILE;
		if (is(type, FallingBlockEntity.class)) return FALLING_BLOCK;
		if (is(type, AbstractBoat.class)) return BOAT;
		if (is(type, MinecartHopper.class)) return HOPPER_CART;
		if (is(type, MinecartTNT.class)) return TNT_CART;
		if (is(type, ItemEntity.class)) return ITEM;
		if (is(type, PrimedTnt.class)) return TNT;
		if (is(type, EndCrystal.class)) return CRYSTAL;
		if (is(type, AreaEffectCloud.class)) return CLOUD;
		return is(type, EvokerFangs.class) ? FANGS : PLAIN;
	}

	private static EntityKind findMob(Class<?> type) {
		if (is(type, TamableAnimal.class)) return PET;
		if (is(type, Creeper.class)) return CREEPER;
		if (is(type, Raider.class)) return RAIDER;
		if (is(type, Villager.class)) return VILLAGER;
		if (is(type, Dolphin.class)) return DOLPHIN;
		if (is(type, Allay.class)) return ALLAY;
		if (is(type, Bee.class)) return BEE;
		if (is(type, Vex.class)) return VEX;
		return is(type, Guardian.class) || is(type, Warden.class) ? FAR_ATTACKER : MOB;
	}

	private static boolean is(Class<?> type, Class<? extends Entity> wanted) {
		return wanted.isAssignableFrom(type);
	}
}
