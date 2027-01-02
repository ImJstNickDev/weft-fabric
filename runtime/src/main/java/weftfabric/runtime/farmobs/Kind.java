/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.farmobs;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

import org.jetbrains.annotations.Nullable;

import net.minecraft.world.entity.GlowSquid;
import net.minecraft.world.entity.ambient.Bat;
import net.minecraft.world.entity.animal.Cat;
import net.minecraft.world.entity.animal.Chicken;
import net.minecraft.world.entity.animal.Cod;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.animal.Dolphin;
import net.minecraft.world.entity.animal.Fox;
import net.minecraft.world.entity.animal.MushroomCow;
import net.minecraft.world.entity.animal.Ocelot;
import net.minecraft.world.entity.animal.Panda;
import net.minecraft.world.entity.animal.Parrot;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.animal.PolarBear;
import net.minecraft.world.entity.animal.Pufferfish;
import net.minecraft.world.entity.animal.Rabbit;
import net.minecraft.world.entity.animal.Salmon;
import net.minecraft.world.entity.animal.Squid;
import net.minecraft.world.entity.animal.TropicalFish;
import net.minecraft.world.entity.animal.Turtle;
import net.minecraft.world.entity.animal.axolotl.Axolotl;
import net.minecraft.world.entity.animal.camel.Camel;
import net.minecraft.world.entity.animal.frog.Frog;
import net.minecraft.world.entity.animal.goat.Goat;
import net.minecraft.world.entity.animal.horse.Donkey;
import net.minecraft.world.entity.animal.horse.Horse;
import net.minecraft.world.entity.animal.horse.Llama;
import net.minecraft.world.entity.animal.horse.Mule;
import net.minecraft.world.entity.animal.sheep.Sheep;
import net.minecraft.world.entity.animal.wolf.Wolf;
import net.minecraft.world.entity.monster.Bogged;
import net.minecraft.world.entity.monster.CaveSpider;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Drowned;
import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.entity.monster.Silverfish;
import net.minecraft.world.entity.monster.Skeleton;
import net.minecraft.world.entity.monster.Spider;
import net.minecraft.world.entity.monster.Stray;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.monster.ZombieVillager;

/**
 * The mobs that may sleep, by how they move. Only the class itself counts: nobody has read what a subclass of a mod does.
 *
 * <p>Endermites, tadpoles, armadillos and sniffers are left out, because they count something of their own on every tick: until they
 * disappear, grow up or lose an item. There are few of them.
 */
enum Kind {
	WALKER, SWIMMER, FLIER;

	private static final Map<Class<?>, Kind> ALL = new HashMap<>();
	/** The fish of the mod SeaLife 21.10.1. They do nothing that the fish of the game do not do as well. */
	private static final String SEA_LIFE = "fuzs.sealife.world.entity.animal.";
	private static final Set<String> SEA_LIFE_FISH = Set.of("ShoalingFish", "SolitaryFish", "FloordwellingFish", "MantaRay", "ElectricRay", "StingRay", "Piranha");

	static {
		add(WALKER, Zombie.class, Husk.class, ZombieVillager.class, Skeleton.class, Stray.class, Bogged.class, Creeper.class, Spider.class, CaveSpider.class,
				Silverfish.class, EnderMan.class, Cow.class, MushroomCow.class, Pig.class, Sheep.class, Chicken.class, Rabbit.class, Wolf.class, Fox.class,
				Cat.class, Ocelot.class, Horse.class, Donkey.class, Mule.class, Llama.class, Goat.class, Panda.class, PolarBear.class, Parrot.class, Camel.class);
		add(SWIMMER, Cod.class, Salmon.class, TropicalFish.class, Pufferfish.class, Squid.class, GlowSquid.class, Dolphin.class, Axolotl.class, Drowned.class,
				Turtle.class, Frog.class);
		add(FLIER, Bat.class);
	}

	private static void add(Kind kind, Class<?>... types) {
		for (Class<?> type : types) ALL.put(type, kind);
	}

	/** Null for everybody who never sleeps. */
	static @Nullable Kind of(Class<?> type) {
		Kind kind = ALL.get(type);
		return kind == null && type.getName().startsWith(SEA_LIFE) && SEA_LIFE_FISH.contains(type.getSimpleName()) ? SWIMMER : kind;
	}

	/** Whether a mob of this kind is on its way somewhere, so that it must not stop. Bats and fish always move, unless the fish is on land. */
	boolean isOnItsWay(boolean inWater, boolean onGround, double speedSquared) {
		if (this == FLIER) return false;
		if (inWater) return this == WALKER;

		return !onGround || speedSquared > 1.0E-5;
	}
}
