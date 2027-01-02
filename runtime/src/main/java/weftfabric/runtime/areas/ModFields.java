/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.areas;

import java.lang.ref.WeakReference;
import java.util.HashMap;
import java.util.Map;

import org.jetbrains.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.entity.PersistentEntitySectionManager;

/**
 * What a mod keeps in one field of the whole server or level for a moment, between two of its own steps. Each area has one of
 * these instead, and everybody else shares {@link #OUTSIDE}, as he shared the field of the mod. The declarations in
 * {@code mixin.areas} name the fields.
 */
public final class ModFields {
	private static final ModFields OUTSIDE = new ModFields();

	/** Server Messages puts its own text in place of one of the game at the moment. */
	private boolean isParsing;
	/** Server Messages: about whom the next message is. */
	final Map<Object, Object> messageContexts = new HashMap<>();
	/** Integrated Circuit: false while a wire asks what reaches it from others than wires. */
	private boolean wiresGivePower = true;
	/** Architectury: to which level an entity is about to be added, and by whom. */
	private @Nullable PersistentEntitySectionManager<?> adding;
	private @Nullable WeakReference<ServerLevel> levelOfAdding;
	/** Lithium: the place of the random tick that is being looked for. */
	private final BlockPos.MutableBlockPos randomPos = new BlockPos.MutableBlockPos();
	/** Spiky Spikes: a spike that leaves no loot hurts somebody. */
	private boolean isWithoutLoot;

	/** Fields of mods for the area of the calling thread. */
	private static ModFields mine() {
		Here here = Here.get();
		return here == null ? OUTSIDE : here.mods;
	}

	/** A turn that broke off must not leave this behind. */
	void startTurn() {
		isWithoutLoot = false;
	}

	public static boolean isParsing() {
		return mine().isParsing;
	}

	public static void setParsing(boolean value) {
		mine().isParsing = value;
	}

	public static boolean wiresGivePower() {
		return mine().wiresGivePower;
	}

	public static void setWiresGivePower(boolean value) {
		mine().wiresGivePower = value;
	}

	public static @Nullable WeakReference<ServerLevel> levelOf(PersistentEntitySectionManager<?> manager) {
		ModFields mine = mine();
		return mine.adding == manager ? mine.levelOfAdding : null;
	}

	public static void setLevelOf(PersistentEntitySectionManager<?> manager, @Nullable WeakReference<ServerLevel> level) {
		ModFields mine = mine();
		mine.adding = manager;
		mine.levelOfAdding = level;
	}

	public static BlockPos.MutableBlockPos randomPos(ServerLevel level) {
		return mine().randomPos;
	}

	/**
	 * A spike switches the loot of mobs off for the whole server, hurts somebody, and switches it on again. In a turn only the
	 * turn has no loot.
	 *
	 * @return false outside of a turn. Then the rule has to change
	 */
	public static boolean switchLoot() {
		Here here = Here.get();
		if (here == null) return false;

		here.mods.isWithoutLoot = !here.mods.isWithoutLoot;
		return true;
	}

	/** What the rule says in this turn. */
	public static boolean isOn(GameRules.Key<GameRules.BooleanValue> rule, boolean value) {
		return value && (rule != GameRules.RULE_DOMOBLOOT || !mine().isWithoutLoot);
	}
}
