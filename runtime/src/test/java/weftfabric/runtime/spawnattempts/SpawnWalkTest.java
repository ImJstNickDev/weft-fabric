/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.spawnattempts;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumSet;
import java.util.List;
import java.util.Random;
import java.util.concurrent.atomic.AtomicLong;

import com.mojang.serialization.Lifecycle;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.Holder;
import net.minecraft.core.IdMapper;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.RegistrationInfo;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.random.WeightedList;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.NaturalSpawner;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeGenerationSettings;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.biome.BiomeSpecialEffects;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.minecraft.world.level.biome.MobSpawnSettings.SpawnerData;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.border.WorldBorder;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.chunk.PalettedContainerRO;
import net.minecraft.world.level.chunk.Strategy;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.FlatLevelSource;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.storage.LevelData;
import net.minecraft.world.ticks.LevelChunkTicks;

/**
 * Lets the real code of the game make the attempts that our walk calls fruitless, in a small piece of land, and compares
 * the generator. A mob that the walk has overlooked is noticed too: the game cannot make one in this world.
 */
class SpawnWalkTest {
	private static final int MIN_Y = -32, HEIGHT = 64, CHUNKS = 5;
	private static final MobCategory[] CATEGORIES = {MobCategory.MONSTER, MobCategory.CREATURE, MobCategory.AMBIENT, MobCategory.AXOLOTLS, MobCategory.UNDERGROUND_WATER_CREATURE, MobCategory.WATER_AMBIENT};
	private static final List<Holder<Biome>> BIOMES = new ArrayList<>();

	@BeforeAll
	static void startGame() throws ReflectiveOperationException {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
		// tags come with the data packs
		bindTags(Blocks.WATER.defaultBlockState().getFluidState().getType().builtInRegistryHolder(), List.of(FluidTags.WATER));
		bindTags(Blocks.RAIL.builtInRegistryHolder(), List.of(BlockTags.PREVENT_MOB_SPAWNING_INSIDE));

		MappedRegistry<Biome> registry = new MappedRegistry<>(Registries.BIOME, Lifecycle.stable());
		MobSpawnSettings.Builder caves = new MobSpawnSettings.Builder()
				.addSpawn(MobCategory.MONSTER, 100, new SpawnerData(EntityType.ZOMBIE, 4, 4)).addSpawn(MobCategory.MONSTER, 7, new SpawnerData(EntityType.ENDERMAN, 1, 4))
				.addSpawn(MobCategory.AMBIENT, 10, new SpawnerData(EntityType.BAT, 8, 8)).addSpawn(MobCategory.UNDERGROUND_WATER_CREATURE, 10, new SpawnerData(EntityType.GLOW_SQUID, 4, 6))
				.addSpawn(MobCategory.CREATURE, 12, new SpawnerData(EntityType.SHEEP, 2, 3));
		MobSpawnSettings.Builder river = new MobSpawnSettings.Builder()
				.addSpawn(MobCategory.MONSTER, 64, new SpawnerData(EntityType.DROWNED, 1, 1)).addSpawn(MobCategory.MONSTER, 3, new SpawnerData(EntityType.STRIDER, 1, 2))
				.addSpawn(MobCategory.WATER_AMBIENT, 5, new SpawnerData(EntityType.SALMON, 1, 5));

		for (MobSpawnSettings settings : List.of(caves.build(), river.build(), MobSpawnSettings.EMPTY)) {
			Biome biome = new Biome.BiomeBuilder().hasPrecipitation(false).temperature(1).downfall(0).generationSettings(BiomeGenerationSettings.EMPTY).mobSpawnSettings(settings)
					.specialEffects(new BiomeSpecialEffects.Builder().fogColor(0).waterColor(0).waterFogColor(0).skyColor(0).build()).build();
			BIOMES.add(registry.register(ResourceKey.create(Registries.BIOME, ResourceLocation.withDefaultNamespace("b" + BIOMES.size())), biome, RegistrationInfo.BUILT_IN));
		}

		registry.freeze();
		bindTags(BIOMES.get(0), List.of());
		bindTags(BIOMES.get(1), List.of(BiomeTags.REDUCED_WATER_AMBIENT_SPAWNS));
		bindTags(BIOMES.get(2), List.of());
	}

	private static void bindTags(Holder<?> holder, List<?> tags) throws ReflectiveOperationException {
		Method bind = Holder.Reference.class.getDeclaredMethod("bindTags", Collection.class);
		bind.setAccessible(true);
		bind.invoke(holder, tags);
	}

	@SuppressWarnings("unchecked")
	private static <T> T withoutConstructor(Class<T> type) throws ReflectiveOperationException {
		Field unsafe = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
		unsafe.setAccessible(true);
		return (T) ((sun.misc.Unsafe) unsafe.get(null)).allocateInstance(type);
	}

	/** Knows its cells like a section in the game. */
	private static final class Section extends LevelChunkSection implements SpawnCells.Known {
		private long[] cells;

		Section(PalettedContainer<BlockState> states, PalettedContainerRO<Holder<Biome>> biomes) {
			super(states, biomes);
		}

		@Override
		public long weft$closedCells() {
			return cells[0];
		}

		@Override
		public long weft$airCells() {
			return cells[1];
		}
	}

	private static final class Land extends ServerLevel {
		private Chunks chunks;
		private List<ServerPlayer> players;
		private WorldBorder border;
		private BiomeManager biomes;
		private LevelData.RespawnData respawn;

		private Land() {
			super(null, null, null, null, null, null, false, 0, null, false, null);
		}

		static Land create(Random random) throws ReflectiveOperationException {
			Land land = withoutConstructor(Land.class);
			Field generator = Level.class.getDeclaredField("random");
			generator.setAccessible(true);
			generator.set(land, new LegacyRandomSource(random.nextLong()));
			land.border = new WorldBorder();
			land.respawn = new LevelData.RespawnData(GlobalPos.of(Level.OVERWORLD, new BlockPos(20, 0, 20)), 0, 0);
			land.chunks = withoutConstructor(Chunks.class);
			land.chunks.generator = withoutConstructor(Lists.class);
			land.chunks.all = new LevelChunk[CHUNKS * CHUNKS];
			land.biomes = new BiomeManager((x, y, z) -> land.getChunk(x >> 2, z >> 2) == null ? BIOMES.get(2) : land.getChunk(x >> 2, z >> 2).getNoiseBiome(x, y, z), 42);

			IdMapper<Holder<Biome>> ids = new IdMapper<>();
			BIOMES.forEach(ids::add);
			Strategy<BlockState> states = Strategy.createForBlockStates(Block.BLOCK_STATE_REGISTRY);
			Strategy<Holder<Biome>> biomes = Strategy.createForBiomes(ids);

			for (int i = 0; i < land.chunks.all.length; i++) {
				LevelChunkSection[] sections = new LevelChunkSection[HEIGHT / 16];

				for (int j = 0; j < sections.length; j++) {
					PalettedContainer<Holder<Biome>> kinds = new PalettedContainer<>(BIOMES.get(random.nextInt(8) < 6 ? i % 2 : 2), biomes);
					if (random.nextInt(4) == 0) kinds.set(random.nextInt(4), random.nextInt(4), random.nextInt(4), BIOMES.get(random.nextInt(3)));
					sections[j] = new Section(new PalettedContainer<>(Blocks.AIR.defaultBlockState(), states), kinds);
					if (j < sections.length - 1) fill(sections[j], random);
					((Section) sections[j]).cells = SpawnCells.learn(sections[j]);
				}

				ChunkPos pos = new ChunkPos(i % CHUNKS, i / CHUNKS);
				land.chunks.all[i] = new LevelChunk(land, pos, UpgradeData.EMPTY, new LevelChunkTicks<>(), new LevelChunkTicks<>(), 0, sections, null, null);
				Heightmap.primeHeightmaps(land.chunks.all[i], EnumSet.of(Heightmap.Types.WORLD_SURFACE));
			}

			return land;
		}

		/** Rock with caves, lakes and single blocks that are neither open nor closed. */
		private static void fill(LevelChunkSection section, Random random) {
			BlockState water = Blocks.WATER.defaultBlockState();
			List<BlockState> odd = List.of(Blocks.SOUL_SAND.defaultBlockState(), Blocks.STONE_SLAB.defaultBlockState(), Blocks.RAIL.defaultBlockState(), Blocks.LAVA.defaultBlockState(),
					Blocks.BARRIER.defaultBlockState().setValue(BlockStateProperties.WATERLOGGED, true), Blocks.OAK_LEAVES.defaultBlockState(), Blocks.REDSTONE_BLOCK.defaultBlockState(), water);

			for (int i = 0; i < 4096; i++) section.setBlockState(i & 15, i >> 8, i >> 4 & 15, Blocks.STONE.defaultBlockState(), false);

			for (int cave = 0; cave < 6; cave++) {
				BlockState inside = random.nextInt(3) == 0 ? water : Blocks.AIR.defaultBlockState();
				int x = random.nextInt(12), y = random.nextInt(12), z = random.nextInt(12), width = 2 + random.nextInt(11);

				for (int i = 0; i < 4096; i++) {
					int atX = i & 15, atY = i >> 8, atZ = i >> 4 & 15;
					if (atX >= x && atX < x + width && atY >= y && atY < y + width && atZ >= z && atZ < z + width) section.setBlockState(atX, atY, atZ, inside, false);
				}
			}

			for (int i = 0; i < 60; i++) section.setBlockState(random.nextInt(16), random.nextInt(16), random.nextInt(16), odd.get(random.nextInt(odd.size())), false);
		}

		@Override
		public int getMinY() {
			return MIN_Y;
		}

		@Override
		public int getHeight() {
			return HEIGHT;
		}

		@Override
		public long getGameTime() {
			return 0;
		}

		@Override
		public ResourceKey<Level> dimension() {
			return Level.OVERWORLD;
		}

		@Override
		public LevelData.RespawnData getRespawnData() {
			return respawn;
		}

		@Override
		public List<ServerPlayer> players() {
			return players;
		}

		@Override
		public WorldBorder getWorldBorder() {
			return border;
		}

		@Override
		public BiomeManager getBiomeManager() {
			return biomes;
		}

		@Override
		public StructureManager structureManager() {
			return null;
		}

		@Override
		public ServerChunkCache getChunkSource() {
			return chunks;
		}

		@Override
		public LevelChunk getChunk(int x, int z) {
			return chunks.getChunkNow(x, z);
		}

		@Override
		public BlockState getBlockState(BlockPos pos) {
			return getChunk(pos.getX() >> 4, pos.getZ() >> 4).getBlockState(pos);
		}

		@Override
		public FluidState getFluidState(BlockPos pos) {
			return getBlockState(pos).getFluidState();
		}

		/** One chunk is loaded, but nothing lives there. */
		@Override
		public boolean canSpawnEntitiesInChunk(ChunkPos pos) {
			return chunks.getChunkNow(pos.x, pos.z) != null && !(pos.x == 2 && pos.z == 1);
		}
	}

	private static final class Chunks extends ServerChunkCache {
		private LevelChunk[] all;
		private ChunkGenerator generator;

		private Chunks() {
			super(null, null, null, null, null, null, 0, 0, false, null, null);
		}

		@Override
		public ChunkGenerator getGenerator() {
			return generator;
		}

		@Override
		public LevelChunk getChunkNow(int x, int z) {
			return x >= 0 && x < CHUNKS && z >= 0 && z < CHUNKS ? all[z * CHUNKS + x] : null;
		}

		@Override
		public ChunkAccess getChunk(int x, int z, ChunkStatus status, boolean load) {
			return getChunkNow(x, z);
		}
	}

	/** There are no structures. */
	private static final class Lists extends FlatLevelSource {
		private Lists() {
			super(null);
		}

		@Override
		public WeightedList<SpawnerData> getMobsAt(Holder<Biome> biome, StructureManager structures, MobCategory category, BlockPos pos) {
			return biome.value().getMobSettings().getMobs(category);
		}
	}

	private static final class Somebody extends ServerPlayer {
		private double x, y, z;
		private boolean spectator;

		private Somebody() {
			super(null, null, null, null);
		}

		static ServerPlayer at(double x, double y, double z, boolean spectator) throws ReflectiveOperationException {
			Somebody ret = withoutConstructor(Somebody.class);
			ret.x = x;
			ret.y = y;
			ret.z = z;
			ret.spectator = spectator;
			return ret;
		}

		@Override
		public boolean isSpectator() {
			return spectator;
		}

		@Override
		public double distanceToSqr(double toX, double toY, double toZ) {
			return (toX - x) * (toX - x) + (toY - y) * (toY - y) + (toZ - z) * (toZ - z);
		}
	}

	@SuppressWarnings("unchecked")
	private static SpawnWalk walk(Land land) throws ReflectiveOperationException {
		Method mobsAt = NaturalSpawner.class.getDeclaredMethod("mobsAt", ServerLevel.class, StructureManager.class, ChunkGenerator.class, MobCategory.class, BlockPos.class, Holder.class);
		mobsAt.setAccessible(true);

		return new SpawnWalk(land, (level, structures, generator, category, pos, biome) -> {
			try {
				return (WeightedList<SpawnerData>) mobsAt.invoke(null, level, structures, generator, category, pos, biome);
			} catch (ReflectiveOperationException e) {
				throw new AssertionError(e);
			}
		});
	}

	/** Returns how many attempts ended without a mob. */
	private static int compareAttempts(Land land, int attempts) throws ReflectiveOperationException {
		SpawnWalk walk = walk(land);
		Field field = LegacyRandomSource.class.getDeclaredField("seed");
		field.setAccessible(true);
		AtomicLong seed = (AtomicLong) field.get(land.random);
		int ended = 0;

		for (int i = 0; i < attempts; i++) {
			MobCategory category = CATEGORIES[i % CATEGORIES.length];
			LevelChunk chunk = land.getChunk(1 + i / CATEGORIES.length % 3, 1 + i / CATEGORIES.length / 3 % 3);
			long before = seed.get(), after = walk.tryWithoutMob(chunk, category, before);

			if (after == SpawnWalk.UNDECIDED) {
				land.random.nextInt();
				continue;
			}

			ended++;
			NaturalSpawner.spawnCategoryForChunk(category, land, chunk, (type, pos, at) -> true, (mob, at) -> { });
			assertEquals(seed.get(), after, () -> category + " in chunk " + chunk.getPos() + " with the generator at " + before);
		}

		return ended;
	}

	@Test
	void drawsTheNumbersOfTheGame() throws ReflectiveOperationException {
		Random random = new Random(1);

		for (int world = 0; world < 12; world++) {
			Land land = Land.create(random);
			// one in the land, so that some steps are too close, a spectator, and one so far up that nothing may appear at the bottom
			land.players = switch (world % 4) {
			case 0 -> List.of(Somebody.at(40, 0, 40, false), Somebody.at(30, -10, 50, true));
			case 1 -> List.of(Somebody.at(70, 125, 10, false));
			case 2 -> List.of(Somebody.at(40, 20, 90, false), Somebody.at(-10, -20, 40, false));
			default -> List.of(Somebody.at(30, 0, 30, true));
			};
			int attempts = 30000, ended = compareAttempts(land, attempts);
			// nothing appears around a spectator
			assertTrue(world % 4 == 3 ? ended == attempts : ended > attempts / 2 && ended < attempts, ended + " of " + attempts);
		}
	}

	@Test
	void onlyCallsACellClosedIfNothingFitsInside() {
		assertTrue(SpawnCells.isClosed(Blocks.DEEPSLATE.defaultBlockState()));

		for (Block block : List.of(Blocks.AIR, Blocks.WATER, Blocks.SOUL_SAND, Blocks.OAK_LEAVES, Blocks.GLASS, Blocks.SHULKER_BOX, Blocks.MOVING_PISTON, Blocks.STONE_SLAB)) {
			assertFalse(SpawnCells.isClosed(block.defaultBlockState()), block::toString);
		}

		assertFalse(SpawnCells.isClosed(Blocks.BARRIER.defaultBlockState().setValue(BlockStateProperties.WATERLOGGED, true)));
	}
}
