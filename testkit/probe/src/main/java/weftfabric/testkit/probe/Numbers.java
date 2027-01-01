/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.probe;

import java.io.BufferedWriter;
import java.io.IOException;
import java.io.Writer;
import java.nio.file.Files;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;

import com.google.gson.Gson;
import it.unimi.dsi.fastutil.ints.Int2IntMap;
import it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CollectionTag;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MerchantContainer;
import net.minecraft.world.inventory.ResultContainer;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.entity.EntitySectionStorage;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/**
 * Looks for every numbered item of the harness, wherever it is: in a container, on the ground, in the hands of a mob, inside
 * another item, in an open screen. It reads what the game would save, so it also finds what mods keep in places of their own.
 *
 * <p>A place is a text with the level, the kind of thing that holds the item, and where or whose it is.
 */
final class Numbers {
	/** The number is in the custom data of the item. Items of one stack share it. */
	private static final String KEY = "weft";
	/** A shulker box loses that when it is placed, but it keeps its name. So the number of a box is in the name. */
	private static final String NAMED = KEY + " ";
	/** What sits on an entity and the pearls that a player has thrown are entities of their own. */
	private static final Set<String> OTHER_ENTITIES = Set.of("Passengers", "RootVehicle", "ender_pearls");
	private static final String ATTACHMENTS = "fabric:attachments";
	/** The worn backpack is in a component as well. New players share one attachment, so it can even be the backpack of somebody else. */
	private static final String WORN_BACKPACK = "travelersbackpack:travelers_backpack";
	/** These only show which items a machine or a backpack looks for: the memory of its slots, and the filter of a collector. */
	private static final Set<String> SAMPLES = Set.of("travelersbackpack:slots",
			"filter0", "filter1", "filter2", "filter3", "filter4", "filter5", "filter6", "filter7", "filter8");
	/** The same for everything inside these parts of a backpack. */
	private static final Set<String> FILTERS = Set.of("travelersbackpack:pickup_upgrade", "travelersbackpack:magnet_upgrade",
			"travelersbackpack:void_upgrade", "travelersbackpack:feeding_upgrade", "travelersbackpack:refill_upgrade");
	/** Such an arrow was made by the bow or the crossbow, and nobody can pick it up. */
	private static final String GHOST = "minecraft:intangible_projectile";

	/** Number, then place, then how many. */
	private final Map<Integer, Map<String, Integer>> places = new TreeMap<>();
	private final Int2IntMap totals = new Int2IntOpenHashMap();
	private final Writer changes;

	Numbers() throws IOException {
		changes = new BufferedWriter(Files.newBufferedWriter(Scenario.FOLDER.resolve("numbers.txt")));
	}

	/** Counts everything that is loaded and writes a line for every number of which there are more or fewer than before. */
	void count(MinecraftServer server, int tick) throws IOException {
		places.clear();
		RegistryOps<Tag> ops = server.registryAccess().createSerializationContext(NbtOps.INSTANCE);

		for (ServerLevel level : server.getAllLevels()) {
			searchLevel(level, level.dimension().location().getPath() + " ", ops);
		}

		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			searchMenu(player.inventoryMenu, player, ops);

			if (player.containerMenu != player.inventoryMenu) {
				searchMenu(player.containerMenu, player, ops);
			}
		}

		for (int number : totals.keySet()) {
			places.computeIfAbsent(number, key -> new TreeMap<>());
		}

		for (Map.Entry<Integer, Map<String, Integer>> entry : places.entrySet()) {
			int total = entry.getValue().values().stream().mapToInt(Integer::intValue).sum();

			if (totals.put((int) entry.getKey(), total) != total) {
				changes.write(tick + " " + entry.getKey() + " " + total + "\n");
			}
		}
	}

	/** Writes where each of them was in the end. */
	void finish() throws IOException {
		changes.close();
		Files.writeString(Scenario.FOLDER.resolve("numbers.json"), new Gson().toJson(places) + "\n");
	}

	private void searchLevel(ServerLevel level, String name, RegistryOps<Tag> ops) {
		Set<Entity> entities = Collections.newSetFromMap(new IdentityHashMap<>());
		level.getAllEntities().forEach(entities::add);
		// one that has left the loaded chunks is not in that list any more, but it is still there and is saved with its chunk
		EntitySectionStorage<Entity> sections = level.entityManager.sectionStorage;
		sections.getAllChunksWithExistingSections().forEach(chunk -> sections.getExistingSectionsInChunk(chunk).forEach(section -> section.getEntities().forEach(entities::add)));
		entities.forEach(entity -> searchEntity(entity, name));

		for (LevelChunk chunk : TickState.chunks(level)) {
			for (BlockEntity block : chunk.getBlockEntities().values()) {
				search(block.saveWithFullMetadata(level.registryAccess()), name + block(chunk, block.getBlockPos()), 1);
			}

			chunk.pendingBlockEntities.forEach((pos, data) -> { // in a chunk that does not tick they wait for somebody who needs them
				if (!chunk.getBlockEntities().containsKey(pos)) {
					search(data, name + block(chunk, pos), 1);
				}
			});
		}

		for (Map.Entry<SavedDataType<?>, Optional<SavedData>> entry : level.getDataStorage().cache.entrySet()) {
			if (entry.getValue().isPresent()) {
				search(level.getDataStorage().encodeUnchecked(entry.getKey(), entry.getValue().get(), ops), name + "saved_data " + entry.getKey().id(), 1);
			}
		}
	}

	private static String block(LevelChunk chunk, BlockPos pos) {
		return BuiltInRegistries.BLOCK.getKey(chunk.getBlockState(pos).getBlock()).getPath() + " " + pos.toShortString();
	}

	private void searchEntity(Entity entity, String level) {
		CompoundTag data = FullState.save(entity);
		OTHER_ENTITIES.forEach(data::remove);
		data.getCompound(ATTACHMENTS).ifPresent(all -> all.remove(WORN_BACKPACK));

		if (entity instanceof AbstractArrow arrow) {
			data.remove("weapon"); // only a copy of the bow

			if (arrow.pickup != AbstractArrow.Pickup.ALLOWED) {
				data.remove("item");
			}
		} else if (entity instanceof FireworkRocketEntity) {
			data.getCompound("FireworksItem").ifPresent(item -> item.remove("count")); // one rocket, with a copy of the stack it came from
		}

		search(data, level + entity.getType().toShortString() + " " + entity.blockPosition().toShortString(), 1);
	}

	/** What a player has at the cursor, in a crafting grid, in an anvil and so on is nowhere else until the screen is closed. */
	private void searchMenu(AbstractContainerMenu menu, ServerPlayer player, RegistryOps<Tag> ops) {
		String owner = player.level().dimension().location().getPath() + " %s of " + player.getScoreboardName();
		searchStack(menu.getCarried(), owner.formatted("cursor"), ops);

		for (Slot slot : menu.slots) {
			if (belongsToMenu(slot.container) && slot.mayPlace(slot.getItem())) { // the result of a recipe is not there yet: no slot for results takes anything
				searchStack(slot.getItem(), owner.formatted("screen"), ops);
			}
		}
	}

	/** The other containers are blocks, entities or players, which are searched as well. */
	private static boolean belongsToMenu(Container container) {
		Class<?> around = container.getClass().getEnclosingClass();
		return container instanceof TransientCraftingContainer || container instanceof MerchantContainer
				|| around != null && AbstractContainerMenu.class.isAssignableFrom(around) && !(container instanceof ResultContainer);
	}

	private void searchStack(ItemStack stack, String place, RegistryOps<Tag> ops) {
		if (!stack.isEmpty()) {
			ItemStack.CODEC.encodeStart(ops, stack.copyWithCount(1)).ifSuccess(tag -> search(tag, place, stack.getCount()));
		}
	}

	/** With a stack of boxes everything inside is there several times. */
	private void search(Tag tag, String place, int times) {
		if (tag instanceof CompoundTag compound) {
			Optional<CompoundTag> components = compound.getCompound("components");

			if (components.filter(all -> all.contains(GHOST)).isPresent()) {
				return;
			}

			int count = components.isPresent() ? times * count(compound) : times;
			components.flatMap(all -> all.getCompound("minecraft:custom_data")).flatMap(data -> data.getInt(KEY))
					.or(() -> components.flatMap(all -> all.getString("minecraft:custom_name")).or(() -> compound.getString("CustomName"))
							.filter(name -> name.startsWith(NAMED)).map(name -> Integer.parseInt(name.substring(NAMED.length()))))
					.ifPresent(number -> places.computeIfAbsent(number, key -> new TreeMap<>()).merge(place, count, Integer::sum));

			if (compound.getString("id").filter(FILTERS::contains).isPresent()) {
				return;
			}

			for (Map.Entry<String, Tag> entry : compound.entrySet()) {
				if (!SAMPLES.contains(entry.getKey())) {
					search(entry.getValue(), place, count);
				}
			}
		} else if (tag instanceof CollectionTag list) {
			for (Tag element : list) {
				search(element, place, times);
			}
		}
	}

	/** The chests with bigger stacks write it with a capital letter. */
	private static int count(CompoundTag stack) {
		return stack.getInt("count").or(() -> stack.getInt("Count")).orElse(1);
	}
}
