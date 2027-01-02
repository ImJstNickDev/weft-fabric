/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.quiet;

import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import it.unimi.dsi.fastutil.objects.ObjectCollection;
import org.jetbrains.annotations.Nullable;
import weftfabric.launch.Features;
import weftfabric.runtime.Verify;

import net.minecraft.server.level.ChunkMap;
import net.minecraft.world.entity.Entity;

/** In each tick the game looks at every entity that players can see. Most of them have nothing to send. */
public final class QuietTracker {
	private static final String FEATURE = "quiet-tracker";
	private static final @Nullable Verify VERIFY = Features.isVerified(FEATURE) ? Verify.of(FEATURE) : null;

	private QuietTracker() { }

	/** Returns the entities of {@code all} that the game has to look at, in its order. */
	public static ObjectCollection<?> choose(ChunkMap level, ObjectCollection<?> all) {
		ObjectArrayList<Object> ret = new ObjectArrayList<>();

		for (Object object : all) {
			Tracked tracked = (Tracked) object;

			if (tracked.weft$lastLook().isNeeded(tracked.weft$lastSection(), level, VERIFY != null)) {
				ret.add(object);
			} else if (VERIFY != null) {
				tracked.weft$lastLook().isQuiet = true;
				VERIFY.countComparison();
			}
		}

		return VERIFY == null ? ret : all;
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
