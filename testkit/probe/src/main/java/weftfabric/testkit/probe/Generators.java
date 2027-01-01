/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.probe;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;

import weftfabric.testkit.agent.Streams;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.levelgen.MarsagliaPolarGaussian;
import net.minecraft.world.level.levelgen.SingleThreadedRandomSource;
import net.minecraft.world.level.levelgen.ThreadSafeLegacyRandomSource;
import net.minecraft.world.level.levelgen.XoroshiroRandomSource;

/** The random generators of Minecraft: seeds all of them again when the measurement starts and reads their state. */
public final class Generators {
	/** Those without a seed of their own that exist before the measurement; null afterwards. Guards itself. */
	private static final List<Generator> EARLIER = new ArrayList<>();
	private static volatile boolean measuring;

	private Generators() {
	}

	public static void created(RandomSource source) {
		if (!measuring) {
			Generator generator = new Generator(new WeakReference<>(source), Streams.origin());

			synchronized (EARLIER) {
				EARLIER.add(generator);
			}
		}
	}

	/** Loading a world takes random numbers on several threads, so everything starts again from the seed of the scenario. */
	static void reset(MinecraftServer server, long seed) {
		measuring = true;
		Streams.reset(seed);

		synchronized (EARLIER) {
			for (Generator generator : EARLIER) {
				RandomSource source = generator.source.get();

				if (source != null) {
					source.setSeed(Streams.mix(seed ^ generator.origin));
				}
			}

			EARLIER.clear();
		}

		for (ServerLevel level : server.getAllLevels()) {
			Hash name = new Hash().add(seed).add(level.dimension().location().toString());
			level.random.setSeed(name.value());
			level.randValue = (int) name.add(1).value();

			for (Entity entity : level.getAllEntities()) {
				entity.random.setSeed(new Hash().add(seed).add(entity.getUUID().getMostSignificantBits()).add(entity.getUUID().getLeastSignificantBits()).value());
			}
		}
	}

	static long state(RandomSource source) {
		Hash hash = new Hash();
		MarsagliaPolarGaussian gaussian = null;

		if (source instanceof LegacyRandomSource legacy) {
			hash.add(legacy.seed.get());
			gaussian = legacy.gaussianSource;
		} else if (source instanceof XoroshiroRandomSource xoroshiro) {
			hash.add(xoroshiro.randomNumberGenerator.seedLo).add(xoroshiro.randomNumberGenerator.seedHi);
		} else if (source instanceof SingleThreadedRandomSource single) {
			hash.add(single.seed);
		} else if (source instanceof ThreadSafeLegacyRandomSource threadSafe) {
			hash.add(threadSafe.seed.get());
		} else {
			throw new IllegalStateException("cannot read the state of a " + source.getClass().getName());
		}

		if (gaussian != null && gaussian.haveNextNextGaussian) {
			hash.add(gaussian.nextNextGaussian);
		}

		return hash.value();
	}

	private record Generator(WeakReference<RandomSource> source, long origin) {
	}
}
