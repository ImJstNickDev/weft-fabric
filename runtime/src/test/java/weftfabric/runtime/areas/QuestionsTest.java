/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.areas;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.vehicle.MinecartHopper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.state.BlockState;

/** What has to be known before a turn about the chests of the mod Linked Chests. Here they are ender chests. */
@Timeout(value = 30, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
class QuestionsTest {
	private static final Block LINKED_CHEST = Blocks.ENDER_CHEST;
	/** In the air, so that only what a test builds is around it. */
	private static final BlockPos HERE = new BlockPos(40, 22, 40);

	private final SpawnLevel level = SpawnLevel.create(1, false, false);
	private final Land land = level.ground().land();
	private final Questions questions = Hollow.make(Questions.class);

	@BeforeAll
	static void startGame() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	QuestionsTest() {
		Hollow.set(questions, "level", level);
		Hollow.set(questions, "land", land);
		Hollow.set(questions, "blocks", new LandBlocks(level, land));
		Hollow.set(questions, "linkedChest", LINKED_CHEST);
	}

	/** In the running game mixins add this to every entity. */
	private interface Asked extends AskedEntity {
		@Override
		default @Nullable Journey weft$journey() {
			return null;
		}

		@Override
		default @Nullable Cell weft$cell() {
			return null;
		}

		@Override
		default void weft$setCell(@Nullable Cell cell) { }
	}

	private final class Item extends ItemEntity implements Asked {
		private Item(double x, double y, double z, double fall) {
			super(QuestionsTest.this.level, x, y, z, new ItemStack(Items.STONE), 0, -fall, 0);
		}

		@Override
		public EntityKind weft$kind() {
			return EntityKind.ITEM;
		}
	}

	private final class Cart extends MinecartHopper implements Asked {
		private Cart(double x, double y, double z) {
			super(EntityType.HOPPER_MINECART, QuestionsTest.this.level);
			setPos(x, y, z);
		}

		@Override
		public EntityKind weft$kind() {
			return EntityKind.HOPPER_CART;
		}
	}

	private void put(BlockPos pos, BlockState state) {
		level.setBlock(pos, state, 0, 0);
	}

	private @Nullable Reason ask(Entity entity) {
		return questions.whyAlone(entity, land.cellAt(HERE.getX() >> 4, HERE.getZ() >> 4).area);
	}

	/** @param height above the floor of the hopper */
	private @Nullable Reason askItem(double height, double fall) {
		return ask(new Item(HERE.getX() + 0.5, HERE.getY() + height, HERE.getZ() + 0.5, fall));
	}

	@Test
	void anItemInAHopperBesideALinkedChestIsAlone() {
		assertEquals(EntityKind.ITEM, EntityKind.of(new ItemEntity(level, 0, 0, 0, ItemStack.EMPTY, 0, 0, 0)));

		for (Direction side : HopperBlock.FACING.getPossibleValues()) {
			put(HERE, Blocks.HOPPER.defaultBlockState().setValue(HopperBlock.FACING, side));
			assertNull(askItem(0.7, 0), "no chest");

			put(HERE.relative(side), LINKED_CHEST.defaultBlockState());
			assertEquals(Reason.LINKED_CHEST, askItem(0.7, 0), "in the hopper, which leads " + side);
			assertEquals(Reason.LINKED_CHEST, askItem(1.9, 0), "the hopper reaches so far");
			assertEquals(Reason.LINKED_CHEST, askItem(4.5, 2.5), "in this turn it falls so far");
			assertNull(askItem(4.5, 0), "too high");

			put(HERE, Blocks.HOPPER.defaultBlockState().setValue(HopperBlock.FACING, side == Direction.DOWN ? Direction.NORTH : Direction.DOWN));
			assertNull(askItem(0.7, 0), "the hopper leads somewhere else");
			put(HERE.relative(side), Blocks.AIR.defaultBlockState());
		}
	}

	@Test
	void aCartWithAHopperAtALinkedChestIsAlone() {
		Cart cart = new Cart(HERE.getX() + 0.5, HERE.getY(), HERE.getZ() + 0.5);
		assertNull(ask(cart));

		put(HERE.above(), LINKED_CHEST.defaultBlockState());
		assertEquals(Reason.LINKED_CHEST, ask(cart));
		cart.setEnabled(false);
		assertEquals(Reason.LINKED_CHEST, ask(cart), "the next rail may switch it on before it looks for items");
	}
}
