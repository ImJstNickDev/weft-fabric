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
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;

/**
 * The filters that one sorter controller reaches through its pipes, in the order in which the mod Automatic Sorter finds
 * them.
 *
 * <p>The mod walks through all pipes every six ticks, for every controller, and compares every stack of the first chest
 * with every slot of every other chest. Here the walk is only done again when a block in the area has changed, and a
 * filter is left out when it cannot take any of the items. Items are still moved by the code of the mod.
 *
 * <p>The walk follows SorterControllerBlockEntity.tick of Automatic Sorter 1.4.3 by Luke Smith (MIT).
 */
public final class SorterNetwork {
	private static final String FEATURE = "sorter-network";
	public static final boolean ON = Features.isOn(FEATURE);
	public static final @Nullable Verify VERIFY = Features.isVerified(FEATURE) ? Verify.of(FEATURE) : null;

	private @Nullable BlockPos start;
	private @Nullable ReadArea area;
	private List<FilterBlockEntity> filters = List.of();
	/** Only for verify mode: the filters that the mod has to offer items to, and those it did. */
	private List<FilterBlockEntity> expected = List.of();
	private final List<FilterBlockEntity> offered = new ArrayList<>();
	private boolean finished;

	/** The method of the mod that moves items to the chest behind one filter. */
	public interface Transfer {
		/** Returns how many items may still be moved. */
		int offer(Level level, FilterBlockEntity filter, BlockPos pos, IInventoryAdapter root, int most);
	}

	/** Does what the loop over all pipes does. */
	public void run(Level level, BlockPos start, IInventoryAdapter root, int most, Transfer transfer) {
		update(level, start);
		if (most <= 0) return;

		Set<Item> items = null;
		int left = most;

		for (FilterBlockEntity filter : order()) {
			IInventoryAdapter chest = chestBehind(level, filter);
			if (chest instanceof NoInventoryAdapter) continue;
			// Not earlier, because looking into a chest fills it if it has a loot table.
			if (items == null) items = itemsIn(root);
			if (items.isEmpty()) return;
			if (!canTake(filter, chest, items)) continue;

			left = transfer.offer(level, filter, filter.getBlockPos(), root, left);
			if (left == 0) return;
		}
	}

	/** In verify mode, before the loop of the mod runs. */
	public void expect(Level level, BlockPos start) {
		update(level, start);
		expected = order();
		offered.clear();
		finished = false;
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
	private List<FilterBlockEntity> order() {
		List<FilterBlockEntity> order = new ArrayList<>(filters.size());
		FilterBlockEntity rejects = null;

		for (FilterBlockEntity filter : filters) {
			if (filter.getFilterType() != FilterTypeEnum.REJECTS.getValue()) {
				order.add(filter);
			} else if (rejects == null) {
				rejects = filter;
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

	private void update(Level level, BlockPos start) {
		if (area != null && start.equals(this.start) && area.isUnchanged() && filtersAreThere()) return;

		this.start = start.immutable();
		area = new ReadArea(level);
		filters = new ArrayList<>();
		FilterBlockEntity rejects = null;
		Set<BlockPos> visited = new HashSet<>();
		Queue<BlockPos> queue = new ArrayDeque<>();
		area.read(this.start);
		queue.add(this.start);

		while (!queue.isEmpty()) {
			BlockPos pipe = queue.poll();
			if (!visited.add(pipe)) continue;

			for (Direction direction : Direction.values()) {
				BlockPos pos = pipe.relative(direction);
				BlockState state = area.read(pos);

				if (state.getBlock() instanceof PipeBlock) {
					queue.add(pos);
				} else if (state.getBlock() instanceof FilterBlock && level.getBlockEntity(pos) instanceof FilterBlockEntity filter && state.getValue(FilterBlock.FACING) == direction) {
					filters.add(filter);
					readChest(pos.relative(direction));

					if (filter.getFilterType() != FilterTypeEnum.REJECTS.getValue()) {
						chestBehind(level, filter);
					} else if (rejects == null) {
						rejects = filter;
					}
				}
			}
		}

		// Looking for the chests creates their block entities in a chunk that was just loaded, so it happens in the same order.
		if (rejects != null) chestBehind(level, rejects);
	}

	private boolean filtersAreThere() {
		for (int i = 0; i < filters.size(); i++) {
			if (filters.get(i).isRemoved()) return false;
		}

		return true;
	}

	/** A chest can have its other half in the next chunk. */
	private void readChest(BlockPos pos) {
		BlockState state = area.read(pos);
		if (state.getBlock() instanceof ChestBlock && state.getValue(ChestBlock.TYPE) != ChestType.SINGLE) area.read(pos.relative(ChestBlock.getConnectedDirection(state)));
	}
}
