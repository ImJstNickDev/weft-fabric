/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.spawnattempts;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.util.concurrent.atomic.AtomicLong;

import com.mojang.logging.LogUtils;
import org.jetbrains.annotations.Nullable;
import weftfabric.launch.Features;
import weftfabric.runtime.Verify;
import weftfabric.runtime.areas.LevelRandom;
import weftfabric.runtime.mixin.spawnattempts.LegacyRandomSourceAccessor;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.LegacyRandomSource;

import net.fabricmc.loader.api.FabricLoader;

/** Ends attempts to spawn mobs that lead to nothing without the work of the game, and moves its generator on as far as the game would. */
public final class SpawnAttempts {
	private static final String FEATURE = "spawn-attempts";
	public static final boolean ON = Features.isOn(FEATURE);
	public static final @Nullable Verify VERIFY = Features.isVerified(FEATURE) ? Verify.of(FEATURE) : null;
	/** Below every world. The game ends an attempt that starts there. */
	public static final BlockPos NOWHERE = new BlockPos(0, Integer.MIN_VALUE, 0);
	/** Rules that change the way of an attempt. */
	private static final MethodHandle LAG_FREE_SPAWNING = findRule("carpet", "carpet.CarpetSettings", "lagFreeSpawning");
	private static final MethodHandle OTHER_HEIGHTS = findRule("carpet-tis-addition", "carpettisaddition.CarpetTISAdditionSettings", "naturalSpawningUse13Heightmap");

	private SpawnAttempts() { }

	/** Returns the state of the generator after the attempt, or {@link SpawnWalk#UNDECIDED}. Changes nothing. */
	public static long predict(Level level, LevelChunk chunk, MobCategory category) {
		LegacyRandomSource random = LevelRandom.current(level);
		if (random == null || !(level instanceof SpawnWalk.Keeping keeping) || isOn(LAG_FREE_SPAWNING) || isOn(OTHER_HEIGHTS)) return SpawnWalk.UNDECIDED;

		return keeping.weft$spawnWalk().tryWithoutMob(chunk, category, seed(random).get());
	}

	private static AtomicLong seed(LegacyRandomSource random) {
		return ((LegacyRandomSourceAccessor) random).weft$seed();
	}

	/** Only the calling thread uses this generator. */
	public static void moveOn(Level level, long state) {
		seed(LevelRandom.current(level)).setRelease(state);
	}

	/** After the game has made the attempt itself. If a mob could appear, the game may do both. */
	public static void compare(Level level, LevelChunk chunk, MobCategory category, long predicted, boolean mobCame) {
		if (predicted == SpawnWalk.UNDECIDED) return;

		long state = seed(LevelRandom.current(level)).get();
		VERIFY.compare(true, !mobCame && state == predicted, () -> category + " in chunk " + chunk.getPos() + " of " + level.dimension().location() + ", a mob came: " + mobCame + ", generator " + state + " instead of " + predicted);
	}

	/** Without the mod the rule is off. If this version of the mod has no such rule, nothing is known about it, and the game makes all attempts. */
	private static MethodHandle findRule(String mod, String settings, String name) {
		if (!FabricLoader.getInstance().isModLoaded(mod)) return MethodHandles.constant(boolean.class, false);

		try {
			return MethodHandles.publicLookup().findStaticGetter(Class.forName(settings), name, boolean.class);
		} catch (ReflectiveOperationException e) {
			LogUtils.getLogger().warn("[weft-fabric] {} does nothing, because this version of {} is not known", FEATURE, mod, e);
			return MethodHandles.constant(boolean.class, true);
		}
	}

	private static boolean isOn(MethodHandle rule) {
		try {
			return (boolean) rule.invokeExact();
		} catch (Throwable e) {
			throw new IllegalStateException(e);
		}
	}
}
