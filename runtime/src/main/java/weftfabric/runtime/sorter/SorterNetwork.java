/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.sorter;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Queue;
import java.util.Set;

import cz.lukesmith.automaticsorter.block.custom.FilterBlock;
import cz.lukesmith.automaticsorter.block.custom.PipeBlock;
import cz.lukesmith.automaticsorter.block.entity.FilterBlockEntity;
import cz.lukesmith.automaticsorter.block.entity.FilterBlockEntity.FilterTypeEnum;
import cz.lukesmith.automaticsorter.inventory.inventoryAdapters.IInventoryAdapter;
import cz.lukesmith.automaticsorter.inventory.inventoryAdapters.InventoryAdapter;
import cz.lukesmith.automaticsorter.inventory.inventoryAdapters.NoInventoryAdapter;
import cz.lukesmith.automaticsorter.inventory.inventoryUtils.MainInventoryUtil;
import it.unimi.dsi.fastutil.objects.ReferenceOpenHashSet;
import org.jetbrains.annotations.Nullable;
import weftfabric.launch.Features;
import weftfabric.runtime.Verify;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.RandomizableContainer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;

/**
 * The filters that one sorter controller reaches through its pipes, in the order in which the mod Automatic Sorter finds
 * them.
 *
 * <p>The mod walks through the pipes every six ticks, for every controller, and compares every stack of the first chest
 * with every slot of every other chest. Here the walk is only done again when a block in the area has changed, and a
 * filter is left out when it cannot take any of the items. Items are still moved by the code of the mod.
 *
 * <p>How far the mod gets depends on the items: when its limit is reached, it leaves out the pipes behind that filter. So
 * our shortcut is only used while it does not matter how far it gets. If there is a chunk to load, a block entity to make
 * or a chest to fill with loot somewhere on the way, the mod walks by itself.
 *
 * <p>The walk follows SorterControllerBlockEntity.tick of Automatic Sorter 1.4.3 by Luke Smith (MIT).
 */
public final class SorterNetwork {
	private static final String FEATURE = "sorter-network";
	public static final boolean ON = Features.isOn(FEATURE);
	public static final @Nullable Verify VERIFY = Features.isVerified(FEATURE) ? Verify.of(FEATURE) : null;

	/**
	 * A filter and what is behind it.
	 *
	 * @param number how many filters the mod finds earlier
	 */
	private record Target(int number, FilterBlockEntity filter, @Nullable BlockEntity chest, @Nullable BlockEntity otherHalf) {
		boolean isForRejects() {
			return filter.getFilterType() == FilterTypeEnum.REJECTS.getValue();
		}

		boolean isThere() {
			return !filter.isRemoved() && (chest == null || !chest.isRemoved()) && (otherHalf == null || !otherHalf.isRemoved());
		}

		/** The mod looks into the chest behind this kind of filter even when its limit is reached. */
		boolean fillsChest() {
			return filter.getFilterType() == FilterTypeEnum.IN_INVENTORY.getValue() && (isUnopened(chest) || isUnopened(otherHalf));
		}

		private static boolean isUnopened(@Nullable BlockEntity chest) {
			return chest instanceof RandomizableContainer container && container.getLootTable() != null;
		}
	}

	private @Nullable BlockPos start;
	private @Nullable ReadArea area;
	private List<Target> targets = List.of();
	/** Whether all pipes, filters and chests could be read without an effect. */
	private boolean complete;
	/** If not, this chunk was not there, or null if a block entity has to be made first. */
	private @Nullable ChunkPos missing;
	/** Only for verify mode: the filters that the mod has to offer items to, and those it did. */
	private List<FilterBlockEntity> expected = List.of();
	private final List<FilterBlockEntity> offered = new ArrayList<>();
	private boolean finished;

	/** The method of the mod that moves items to the chest behind one filter. */
	public interface Transfer {
		/** Returns how many items may still be moved. */
		int offer(Level level, FilterBlockEntity filter, BlockPos pos, IInventoryAdapter root, int most);
	}

	/** Does what the loop over all pipes does. Returns false if the mod has to do it. */
	public boolean run(Level level, BlockPos start, IInventoryAdapter root, int most, Transfer transfer) {
		if (!isKnown(level, start, most)) return false;

		Set<Item> items = null;
		int left = most;

		for (Target target : order()) {
			FilterBlockEntity filter = target.filter;
			IInventoryAdapter chest = chestBehind(level, filter);
			if (chest instanceof NoInventoryAdapter) continue;
			// Not earlier, because looking into a chest fills it if it has a loot table.
			if (items == null) items = itemsIn(root);
			if (items.isEmpty()) break;
			if (!canTake(filter, chest, items)) continue;

			left = transfer.offer(level, filter, filter.getBlockPos(), root, left);

			if (left == 0 && !target.isForRejects()) {
				area.askFor(target.number); // The mod has come at least this far.
				return true;
			}
		}

		area.askFor(targets.size());
		return true;
	}

	/** In verify mode, before the loop of the mod runs. Returns false if there is nothing to compare. */
	public boolean expect(Level level, BlockPos start, int most) {
		if (!isKnown(level, start, most)) return false;

		expected = order().stream().map(Target::filter).toList();
		offered.clear();
		finished = false;
		return true;
	}

	/** In verify mode, instead of offering the items directly. */
	public int watch(Level level, FilterBlockEntity filter, BlockPos pos, IInventoryAdapter root, int most, Transfer transfer) {
		if (most <= 0) return transfer.offer(level, filter, pos, root, most);

		IInventoryAdapter chest = chestBehind(level, filter);
		boolean possible = !(chest instanceof NoInventoryAdapter) && canTake(filter, chest, itemsIn(root));
		int left = transfer.offer(level, filter, pos, root, most);
		if (!possible && left != most) VERIFY.report(() -> "items were moved to " + pos + ", which was left out");

		offered.add(filter);
		finished = left == 0;
		return left;
	}

	/** In verify mode, after the loop of the mod. */
	public void compare() {
		VERIFY.countComparison();
		boolean same = finished ? expected.size() >= offered.size() && expected.subList(0, offered.size()).equals(offered) : expected.equals(offered);
		if (!same) VERIFY.report(() -> "from " + start + " expected " + positions(expected) + ", but the mod went to " + positions(offered));
	}

	private static List<BlockPos> positions(List<FilterBlockEntity> filters) {
		return filters.stream().map(FilterBlockEntity::getBlockPos).toList();
	}

	/** Every filter that gets a turn: the ordinary ones first, then the first one for rejected items. */
	private List<Target> order() {
		List<Target> order = new ArrayList<>(targets.size());
		Target rejects = null;

		for (Target target : targets) {
			if (!target.isForRejects()) {
				order.add(target);
			} else if (rejects == null) {
				rejects = target;
			}
		}

		if (rejects != null) order.add(rejects);
		return order;
	}

	private static IInventoryAdapter chestBehind(Level level, FilterBlockEntity filter) {
		return MainInventoryUtil.getInventoryAdapter(level, filter.getBlockPos().relative(filter.getBlockState().getValue(FilterBlock.FACING)));
	}

	private static Set<Item> itemsIn(IInventoryAdapter chest) {
		Set<Item> items = new ReferenceOpenHashSet<>();

		for (ItemStack stack : chest.getAllStacks()) {
			if (!stack.isEmpty()) items.add(stack.getItem());
		}

		return items;
	}

	/** The mod only moves a stack if the filter or the chest behind it already has that item. */
	private static boolean canTake(FilterBlockEntity filter, IInventoryAdapter chest, Set<Item> items) {
		if (filter.getFilterType() == FilterTypeEnum.WHITELIST.getValue()) return hasAny(filter.getItems(), items);
		if (filter.getFilterType() == FilterTypeEnum.IN_INVENTORY.getValue() && chest.getClass() == InventoryAdapter.class) return hasAny(chest.getAllStacks(), items);

		return !items.isEmpty();
	}

	private static boolean hasAny(List<ItemStack> stacks, Set<Item> items) {
		for (int i = 0; i < stacks.size(); i++) {
			if (items.contains(stacks.get(i).getItem())) return true;
		}

		return false;
	}

	/** True if the walk of the mod would change nothing except for the items it moves, and we know all filters. */
	private boolean isKnown(Level level, BlockPos start, int most) {
		// With nothing to move the mod turns back at the first filter, even if there is no chest behind it.
		if (most <= 0) return false;

		boolean unchanged = area != null && start.equals(this.start) && area.isUnchanged() && areThere();
		boolean stillMissing = missing != null && ReadArea.chunkNow(level, missing.toLong()) == null;

		if (!unchanged || !complete && !stillMissing) {
			this.start = start.immutable();
			area = new ReadArea(level);
			targets = new ArrayList<>();
			missing = null;
			complete = walk();
		}

		return complete && !isLootNear();
	}

	private boolean areThere() {
		for (int i = 0; i < targets.size(); i++) {
			if (!targets.get(i).isThere()) return false;
		}

		return true;
	}

	private boolean isLootNear() {
		for (int i = 0; i < targets.size(); i++) {
			if (targets.get(i).fillsChest()) return true;
		}

		return false;
	}

	/** Finds all filters. Returns false if something is not there yet. */
	private boolean walk() {
		Set<BlockPos> visited = new HashSet<>();
		Queue<BlockPos> queue = new ArrayDeque<>();
		queue.add(start);
		if (read(start) == null) return false;

		while (!queue.isEmpty()) {
			BlockPos pipe = queue.poll();
			if (!visited.add(pipe)) continue;

			for (Direction direction : Direction.values()) {
				BlockPos pos = pipe.relative(direction);
				BlockState state = read(pos);
				if (state == null) return false;

				if (state.getBlock() instanceof PipeBlock) {
					queue.add(pos);
				} else if (state.getBlock() instanceof FilterBlock) {
					BlockEntity entity = area.blockEntity(pos);
					if (entity == null) return false;
					if (entity instanceof FilterBlockEntity filter && state.getValue(FilterBlock.FACING) == direction && !add(filter, pos.relative(direction))) return false;
				}
			}
		}

		return true;
	}

	private boolean add(FilterBlockEntity filter, BlockPos pos) {
		BlockState state = read(pos);
		if (state == null || isUnmade(state, pos)) return false;

		BlockPos other = null;

		// A chest can have its other half in the next chunk.
		if (state.getBlock() instanceof ChestBlock && state.getValue(ChestBlock.TYPE) != ChestType.SINGLE) {
			other = pos.relative(ChestBlock.getConnectedDirection(state));
			BlockState otherState = read(other);
			if (otherState == null || isUnmade(otherState, other)) return false;
		}

		targets.add(new Target(targets.size(), filter, area.blockEntity(pos), other == null ? null : area.blockEntity(other)));
		return true;
	}

	private boolean isUnmade(BlockState state, BlockPos pos) {
		return state.hasBlockEntity() && area.blockEntity(pos) == null;
	}

	/** Null if the chunk is not there. */
	private @Nullable BlockState read(BlockPos pos) {
		BlockState state = area.read(pos, targets.size());
		if (state == null) missing = new ChunkPos(pos);

		return state;
	}
}
