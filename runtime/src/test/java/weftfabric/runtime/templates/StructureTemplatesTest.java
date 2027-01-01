/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.templates;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.MultiPackResourceManager;
import net.minecraft.util.datafix.DataFixers;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.structure.pools.StructurePoolElement;
import net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool.Projection;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import net.minecraft.world.level.storage.LevelStorageSource;

class StructureTemplatesTest {
	private static final ResourceLocation NAME = ResourceLocation.parse("pack:tower");

	@BeforeAll
	static void startGame() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	/** Like the game: one template on the disk, 2 x 3 x 4 blocks with one stone. */
	private static final class Shelf implements TemplateShelf {
		private final Map<ResourceLocation, Optional<StructureTemplate>> kept = new ConcurrentHashMap<>();
		private final Map<ResourceLocation, CompoundTag> disk = new ConcurrentHashMap<>(Map.of(NAME, tower(2)));
		private final TemplateReader reader = new TemplateReader(this);
		private CompoundTag content;
		private int reads;
		private Runnable whileReading = () -> { };

		@Override
		public Optional<StructureTemplate> weft$kept(ResourceLocation name) {
			return kept.get(name);
		}

		@Override
		public Optional<StructureTemplate> weft$read(ResourceLocation name) {
			reads++;
			CompoundTag saved = disk.get(name);
			whileReading.run();
			if (saved == null) return Optional.empty();

			content = TemplateReader.content(saved);
			StructureTemplate template = new StructureTemplate();
			template.load(BuiltInRegistries.BLOCK, content);
			return Optional.of(template);
		}

		@Override
		public void weft$keep(ResourceLocation name, Optional<StructureTemplate> template) {
			kept.putIfAbsent(name, template);
		}

		@Override
		public TemplateReader weft$reader() {
			return reader;
		}
	}

	private static CompoundTag tower(int width) {
		CompoundTag stone = new CompoundTag();
		stone.putString("Name", "minecraft:stone");
		CompoundTag block = new CompoundTag();
		block.put("pos", numbers(0, 0, 0));
		block.putInt("state", 0);
		CompoundTag tower = new CompoundTag();
		tower.put("size", numbers(width, 3, 4));
		tower.put("palette", list(stone));
		tower.put("blocks", list(block));
		return tower;
	}

	private static ListTag numbers(int... numbers) {
		ListTag list = new ListTag();
		for (int number : numbers) list.add(IntTag.valueOf(number));
		return list;
	}

	private static ListTag list(CompoundTag... tags) {
		ListTag list = new ListTag();
		list.addAll(List.of(tags));
		return list;
	}

	private static int blocks(StructureTemplate template) {
		return template.filterBlocks(BlockPos.ZERO, new StructurePlaceSettings(), Blocks.STONE).size();
	}

	@Test
	void anOutlineHasTheSizeButNoBlocks() {
		Shelf shelf = new Shelf();
		StructureTemplate outline = shelf.reader.outline(NAME);
		assertEquals(new Vec3i(2, 3, 4), outline.getSize());
		assertEquals(0, blocks(outline));
		assertEquals(Map.of(), shelf.kept);
		assertSame(outline, shelf.reader.outline(NAME));
		assertEquals(1, shelf.reads);
	}

	@Test
	void anOutlineGivesTheSameBoxAsTheTemplate() {
		Shelf shelf = new Shelf();
		StructureTemplate outline = shelf.reader.outline(NAME);
		shelf.reader.read(NAME);
		StructureTemplate whole = shelf.kept.get(NAME).orElseThrow();
		assertEquals(1, blocks(whole));

		for (Rotation rotation : Rotation.values()) {
			StructurePlaceSettings settings = new StructurePlaceSettings().setRotation(rotation);
			assertEquals(whole.getBoundingBox(settings, new BlockPos(5, 6, 7)), outline.getBoundingBox(settings, new BlockPos(5, 6, 7)));
		}
	}

	@Test
	void theTemplateOfTheGameIsAskedIfThereIsOne() {
		Shelf shelf = new Shelf();
		shelf.reader.outline(NAME);
		shelf.reader.read(NAME);
		assertNull(shelf.reader.outline(NAME));
	}

	@Test
	void aMissingTemplateIsLeftToTheGame() {
		Shelf shelf = new Shelf();
		shelf.disk.clear();
		assertNull(shelf.reader.outline(NAME));
		shelf.reader.read(NAME);
		assertEquals(Optional.empty(), shelf.kept.get(NAME));
		assertNull(shelf.reader.outline(NAME));
	}

	@Test
	void nothingOldComesBackAfterAReload() {
		Shelf shelf = new Shelf();
		shelf.whileReading = () -> {
			shelf.reader.forgetAll(shelf.kept::clear);
			shelf.disk.put(NAME, tower(9));
			shelf.whileReading = () -> { };
		};
		shelf.reader.outline(NAME);
		assertEquals(9, shelf.reader.outline(NAME).getSize().getX());

		shelf.whileReading = () -> {
			shelf.reader.forgetAll(shelf.kept::clear);
		};
		shelf.reader.read(NAME);
		assertNull(shelf.kept.get(NAME));
	}

	/** The game begins to forget before it takes the new files. */
	@Test
	void nobodyReadsInTheMiddleOfAReload() throws InterruptedException {
		Shelf shelf = new Shelf();
		Thread reader = new Thread(() -> {
			shelf.reader.outline(NAME);
			shelf.reader.read(NAME);
		});

		shelf.reader.forgetAll(() -> {
			reader.start();
			while (reader.isAlive() && reader.getState() != Thread.State.BLOCKED) Thread.onSpinWait();
			shelf.disk.put(NAME, tower(9));
			shelf.kept.clear();
		});
		reader.join();
		assertEquals(9, shelf.kept.get(NAME).orElseThrow().getSize().getX());
	}

	@Test
	void aReloadForgetsTheSizes() {
		Shelf shelf = new Shelf();
		shelf.reader.outline(NAME);
		shelf.reader.forgetAll(() -> shelf.disk.put(NAME, tower(9)));
		assertEquals(9, shelf.reader.outline(NAME).getSize().getX());
	}

	/** Otherwise the game would take it for a very old one. */
	@Test
	void anOutlineHasTheVersionOfTheGame() {
		Shelf shelf = new Shelf();
		shelf.reader.outline(NAME);
		assertEquals(SharedConstants.getCurrentVersion().dataVersion().version(), NbtUtils.getDataVersion(shelf.content, 0));
		assertEquals(Set.of("size", "DataVersion"), shelf.content.keySet());

		shelf.reader.read(NAME);
		assertSame(shelf.disk.get(NAME), shelf.content);
	}

	/** The whole idea depends on this. A later version of the game could convert the size as well, or read it in another way. */
	@Test
	void theSizeIsTheOneThatTheGameGets(@TempDir Path folder) throws IOException {
		List<Tag> sizes = List.of(numbers(2, 3, 4), numbers(0, 0, 0), numbers(-5, 3, 4), numbers(2, 3), new ListTag(), new IntArrayTag(new int[] {2, 3, 4}), StringTag.valueOf("2"));
		int version = SharedConstants.getCurrentVersion().dataVersion().version();

		try (LevelStorageSource.LevelStorageAccess world = LevelStorageSource.createDefault(folder).createAccess("world")) {
			StructureTemplateManager game = new StructureTemplateManager(new MultiPackResourceManager(PackType.SERVER_DATA, List.of()), world, DataFixers.getDataFixer(), BuiltInRegistries.BLOCK);

			for (int savedWith : new int[] {500, 1343, 2860, version, version + 1000}) {
				for (Tag size : sizes) {
					Shelf shelf = new Shelf();
					CompoundTag saved = NbtUtils.addDataVersion(tower(2), savedWith);
					saved.put("size", size);
					shelf.disk.put(NAME, saved);
					assertEquals(game.readStructure(saved.copy()).getSize(), shelf.reader.outline(NAME).getSize(), () -> size + " of version " + savedWith);
				}
			}
		}
	}

	@Test
	void aForgottenTemplateIsReadAgain() {
		Shelf shelf = new Shelf();
		shelf.reader.outline(NAME);
		shelf.disk.put(NAME, tower(7));
		shelf.reader.forget(NAME);
		assertEquals(7, shelf.reader.outline(NAME).getSize().getX());
	}

	@Test
	void anErrorLeavesNothingBehind() {
		Shelf shelf = new Shelf();
		shelf.whileReading = () -> {
			throw new IllegalStateException("broken");
		};
		assertThrows(IllegalStateException.class, () -> shelf.reader.outline(NAME));
		shelf.whileReading = () -> { };
		shelf.reader.read(NAME);
		assertEquals(1, blocks(shelf.kept.get(NAME).orElseThrow()));
	}

	@Test
	void findsWhatTheGameSaves() {
		StructurePoolElement single = StructurePoolElement.single("pack:house").apply(Projection.RIGID);
		StructurePoolElement legacy = StructurePoolElement.legacy("village/plains/streets/corner_01").apply(Projection.TERRAIN_MATCHING);
		StructurePoolElement list = StructurePoolElement.list(List.of(StructurePoolElement.single("pack:cellar"), StructurePoolElement.single("pack:roof"))).apply(Projection.RIGID);
		CompoundTag starts = starts(piece(single), piece(legacy), piece(list), piece(StructurePoolElement.empty().apply(Projection.RIGID)), piece(single));
		assertEquals(names("pack:house", "minecraft:village/plains/streets/corner_01", "pack:cellar", "pack:roof"), TemplateNames.of(starts).outlines());
		assertEquals(Set.of(), TemplateNames.of(starts).whole());
	}

	@Test
	void findsPiecesWithATemplateOfTheirOwn() {
		CompoundTag starts = starts(piece("minecraft:ecp", "base_floor"), piece("minecraft:wmp", "1x1_a1"), piece("minecraft:shipwreck", "minecraft:shipwreck/with_mast"), piece("minecraft:iglu", "igloo/top"));
		Set<ResourceLocation> names = TemplateNames.of(starts).whole();
		assertEquals(Set.of(), TemplateNames.of(starts).outlines());
		assertEquals(names("end_city/base_floor", "woodland_mansion/1x1_a1", "shipwreck/with_mast", "igloo/top"), names);

		for (ResourceLocation name : names) {
			assertNotNull(Bootstrap.class.getResource("/data/minecraft/structure/" + name.getPath() + ".nbt"), name::toString);
		}
	}

	@Test
	void somethingElseIsNoTemplate() {
		CompoundTag invalid = new CompoundTag();
		invalid.putString("id", "INVALID");
		CompoundTag starts = starts(new CompoundTag(), piece("minecraft:mscorridor", "Not A Name"));
		starts.put("minecraft:mineshaft", invalid);
		starts.putInt("minecraft:fortress", 3);
		TemplateNames none = new TemplateNames(Set.of(), Set.of());
		assertEquals(none, TemplateNames.of(starts));
		assertEquals(none, TemplateNames.of(new CompoundTag()));
	}

	private static Set<ResourceLocation> names(String... names) {
		return Set.of(List.of(names).stream().map(ResourceLocation::parse).toArray(ResourceLocation[]::new));
	}

	private static CompoundTag piece(StructurePoolElement element) {
		CompoundTag piece = new CompoundTag();
		piece.putString("id", "minecraft:jigsaw");
		piece.store("pool_element", StructurePoolElement.CODEC, NbtOps.INSTANCE, element);
		return piece;
	}

	private static CompoundTag piece(String kind, String template) {
		CompoundTag piece = new CompoundTag();
		piece.putString("id", kind);
		piece.putString("Template", template);
		return piece;
	}

	private static CompoundTag starts(CompoundTag... pieces) {
		CompoundTag start = new CompoundTag();
		start.putString("id", "minecraft:village_plains");
		start.put("Children", list(pieces));
		CompoundTag starts = new CompoundTag();
		starts.put("minecraft:village_plains", start);
		return starts;
	}
}
