/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.nearmobs;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import weftfabric.runtime.areas.AreaThread;
import weftfabric.runtime.nearmobs.NearMobs;

import net.minecraft.server.level.ServerEntityGetter;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.entity.PersistentEntitySectionManager;
import net.minecraft.world.phys.AABB;

@Mixin(ServerLevel.class)
abstract class ServerLevelMixin implements ServerEntityGetter {
	@Shadow
	@Final
	private PersistentEntitySectionManager<Entity> entityManager;

	/** Every search for a class ends here. The counts are only for threads that run the game. */
	@Override
	public <T extends Entity> List<T> getEntitiesOfClass(Class<T> type, AABB box, Predicate<? super T> fits) {
		boolean nobody = AreaThread.isInGame(getLevel().getServer()) && NearMobs.nobodyIn(entityManager, type, box);
		if (nobody && NearMobs.VERIFY == null) return new ArrayList<>();

		List<T> found = ServerEntityGetter.super.getEntitiesOfClass(type, box, fits);
		if (nobody) NearMobs.VERIFY.compare(true, found.isEmpty(), () -> "found " + found + " in " + box);
		return found;
	}
}
