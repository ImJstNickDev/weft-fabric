/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.nearmobs;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.UUID;
import java.util.stream.Stream;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.util.AbortableIterationConsumer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.entity.EntityAccess;
import net.minecraft.world.level.entity.EntityInLevelCallback;
import net.minecraft.world.level.entity.EntitySection;
import net.minecraft.world.level.entity.EntitySectionStorage;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.level.entity.Visibility;
import net.minecraft.world.phys.AABB;

class ClassCountsTest {
	private final Random random = new Random(1);
	private final ClassCounts counts = new ClassCounts();
	private final EntitySectionStorage<Thing> storage = new EntitySectionStorage<>(Thing.class, chunk -> ChunkPos.getX(chunk) % 5 == 0 ? Visibility.HIDDEN : Visibility.TICKING);
	private final Long2ObjectOpenHashMap<EntitySection<Thing>> sections = new Long2ObjectOpenHashMap<>();
	private final List<Thing> all = new ArrayList<>();

	@BeforeAll
	static void startGame() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	private static class Thing implements EntityAccess {
		BlockPos place;

		@Override
		public int getId() {
			return 0;
		}

		@Override
		public UUID getUUID() {
			return new UUID(0, 0);
		}

		@Override
		public BlockPos blockPosition() {
			return place;
		}

		@Override
		public AABB getBoundingBox() {
			return new AABB(place);
		}

		@Override
		public void setLevelCallback(EntityInLevelCallback callback) { }

		@Override
		public Stream<? extends EntityAccess> getSelfAndPassengers() {
			return Stream.of(this);
		}

		@Override
		public Stream<? extends EntityAccess> getPassengersAndSelf() {
			return Stream.of(this);
		}

		@Override
		public void setRemoved(Entity.RemovalReason reason) { }

		@Override
		public boolean isRemoved() {
			return false;
		}

		@Override
		public boolean shouldBeSaved() {
			return false;
		}

		@Override
		public boolean isAlwaysTicking() {
			return false;
		}
	}

	private static class Animal extends Thing { }

	private static final class Cow extends Animal { }

	private static final class Golem extends Thing { }

	private EntitySection<Thing> section(long position) {
		EntitySection<Thing> ret = storage.getOrCreateSection(position);
		sections.put(position, ret);
		return ret;
	}

	private void add(Thing thing) {
		thing.place = new BlockPos(random.nextInt(600) - 300, random.nextInt(60), random.nextInt(600) - 300);
		long position = SectionPos.asLong(thing.place);
		section(position).add(thing);
		counts.added(thing, position);
	}

	private void remove(Thing thing) {
		long position = SectionPos.asLong(thing.place);
		assertTrue(section(position).remove(thing));
		counts.removed(thing, position);
	}

	private boolean finds(Class<? extends Thing> type, AABB box) {
		List<Thing> found = new ArrayList<>();
		storage.getEntities(EntityTypeTest.forClass(type), box, thing -> {
			found.add(thing);
			return AbortableIterationConsumer.Continuation.CONTINUE;
		});
		return !found.isEmpty();
	}

	@Test
	void saysNobodyOnlyIfTheGameFindsNobody() {
		int nobody = 0, somebody = 0;

		for (int i = 0; i < 40_000; i++) {
			int dice = random.nextInt(4);

			if (dice == 0 && all.size() < 16) {
				Thing thing = List.of(new Animal(), new Cow(), new Golem()).get(random.nextInt(3));
				add(thing);
				all.add(thing);
			} else if (dice == 1 && !all.isEmpty()) {
				remove(all.remove(random.nextInt(all.size())));
			} else if (!all.isEmpty()) {
				Thing thing = all.get(random.nextInt(all.size()));
				remove(thing);
				add(thing);
			}

			// the classes become known one after the other, when there are entities already
			Class<? extends Thing> type = i < 1000 ? Golem.class : List.of(Animal.class, Cow.class, Golem.class).get(random.nextInt(3));
			BlockPos center = new BlockPos(random.nextInt(600) - 300, 30, random.nextInt(600) - 300);
			AABB box = new AABB(center).inflate(random.nextInt(70), 30, random.nextInt(70));
			boolean found = finds(type, box);

			if (counts.hasNobodyIn(type, box, sections)) {
				nobody++;
				assertTrue(!found, () -> type + " in " + box);
			} else if (found) {
				somebody++;
			}
		}

		assertTrue(nobody > 10_000 && somebody > 1000, "nobody " + nobody + ", somebody " + somebody);
	}

	@Test
	void noLongerCountsWhoHasLeft() {
		AABB everywhere = new AABB(-20, 0, -20, 20, 60, 20);
		Cow cow = new Cow();
		assertTrue(counts.hasNobodyIn(Animal.class, everywhere, sections));
		cow.place = BlockPos.ZERO;
		counts.added(cow, 0);
		assertTrue(!counts.hasNobodyIn(Animal.class, everywhere, sections));
		counts.removed(cow, 0);
		assertTrue(counts.hasNobodyIn(Animal.class, everywhere, sections));
	}
}
