/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.quiet;

import java.util.ArrayList;
import java.util.List;

import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import it.unimi.dsi.fastutil.objects.ObjectCollection;
import org.jetbrains.annotations.Nullable;
import weftfabric.launch.Features;
import weftfabric.runtime.Verify;
import weftfabric.runtime.areas.Slices;

import net.minecraft.server.level.ChunkMap;
import net.minecraft.world.entity.Entity;

/** In each tick the game looks at every entity that players can see. Most of them have nothing to send. */
public final class QuietTracker {
	private static final String FEATURE = "quiet-tracker";
	private static final @Nullable Verify VERIFY = Features.isVerified(FEATURE) ? Verify.of(FEATURE) : null;
	/** For so many it takes the server thread about 0.15 ms alone. */
	private static final int FEWEST = 1500;

	private QuietTracker() { }

	/** Returns the entities of {@code all} that the game has to look at, in its order. */
	public static ObjectCollection<?> choose(ChunkMap level, ObjectCollection<?> all) {
		Object[] every = all.toArray();
		List<?>[] chosen = new List<?>[Slices.count(every.length, FEWEST)];
		Slices.run(every.length, chosen.length, (slice, from, to) -> chosen[slice] = choose(level, every, from, to));
		if (VERIFY != null) return all;

		ObjectArrayList<Object> ret = new ObjectArrayList<>(chosen[0]);
		for (int slice = 1; slice < chosen.length; slice++) ret.addAll(chosen[slice]);
		return ret;
	}

	private static List<Object> choose(ChunkMap level, Object[] every, int from, int to) {
		List<Object> ret = new ArrayList<>();

		for (int i = from; i < to; i++) {
			Tracked tracked = (Tracked) every[i];

			if (tracked.weft$lastLook().isNeeded(tracked.weft$lastSection(), level, VERIFY != null)) {
				ret.add(tracked);
			} else if (VERIFY != null) {
				tracked.weft$lastLook().isQuiet = true;
				VERIFY.countComparison();
			}
		}

		return ret;
	}

	/** Called when something is sent to those who see an entity. */
	public static void noteSent(Tracked tracked, Entity entity) {
		if (VERIFY != null && tracked.weft$lastLook().isQuiet) VERIFY.report(() -> entity + " was not quiet");
	}

	/** Called at the end of the tick of a level. */
	public static void finish(ObjectCollection<?> all) {
		if (VERIFY == null) return;
		for (Object tracked : all) ((Tracked) tracked).weft$lastLook().isQuiet = false;
	}
}
