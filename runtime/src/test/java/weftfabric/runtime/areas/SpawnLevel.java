/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.areas;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.function.Predicate;

import com.mojang.serialization.Lifecycle;
import org.jetbrains.annotations.Nullable;
import weftfabric.runtime.spawnattempts.SpawnWalk;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.Holder;
import net.minecraft.core.IdMapper;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.RegistrationInfo;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.dedicated.DedicatedServer;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.DistanceManager;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.random.WeightedList;
import net.minecraft.world.Difficulty;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.flag.FeatureFlagSet;
import net.minecraft.world.flag.FeatureFlags;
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
import net.minecraft.world.level.border.WorldBorder;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.chunk.Strategy;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.FlatLevelSource;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.storage.LevelData;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.world.ticks.LevelChunkTicks;

/**
 * Four places far from each other, each with a player, caves and nether wart. The real code of the game lets mobs spawn and plants
 * grow in them. Mobs that appear are only written down.
 */
final class SpawnLevel extends ServerLevel {
	static final int PLACES = 4;
	/** In chunks: how far apart the places are, and how wide each of them is. */
	private static final int DISTANCE = 64, WIDTH = 8;
	private static final int MIN_Y = -32, HEIGHT = 64;
	private static final List<Holder<Biome>> BIOMES = new ArrayList<>();
	private static final sun.misc.Unsafe UNSAFE;
	private static final Field SEED;

	static {
		try {
			Field unsafe = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
			unsafe.setAccessible(true);
			UNSAFE = (sun.misc.Unsafe) unsafe.get(null);
			SEED = LegacyRandomSource.class.getDeclaredField("seed");
			SEED.setAccessible(true);
			makeBiomes();
		} catch (ReflectiveOperationException e) {
			throw new LinkageError(e.getMessage(), e);
		}
	}

	private LevelLuck luck;
	private Chunks source;
	private WorldBorder border;
	private BiomeManager biomes;
	private LevelData.RespawnData respawn;
	private List<ServerPlayer> players;
	private SpawnWalk walk;
	private LevelGround ground;
	/** In the order of the level. */
	List<LevelChunk> order;
	/** What appeared, in any order. */
	List<String> mobs;
	boolean isStorm;

	private SpawnLevel() {
		super(null, null, null, null, null, null, false, 0, null, false, null);
	}

	/** In the running game {@code Level.random} does this as well. */
	private static final class LevelLuck extends LegacyRandomSource {
		private SpawnLevel level;

		private LevelLuck() {
			super(0);
		}

		@Override
		public int next(int bits) {
			return Here.get() == null ? super.next(bits) : Here.get().random().next(bits);
		}
	}

	static final class Chunk extends LevelChunk implements TurnTaker {
		private @Nullable Cell cell;

		private Chunk(Level level, ChunkPos pos, LevelChunkSection[] sections) {
			super(level, pos, UpgradeData.EMPTY, new LevelChunkTicks<>(), new LevelChunkTicks<>(), 0, sections, null, null);
		}

		@Override
		public @Nullable Cell weft$cell() {
			return cell;
		}

		@Override
		public void weft$setCell(@Nullable Cell newCell) {
			cell = newCell;
		}
	}

	private static void makeBiomes() throws ReflectiveOperationException {
		bindTags(Blocks.STONE.builtInRegistryHolder(), List.of(BlockTags.BATS_SPAWNABLE_ON));
		MappedRegistry<Biome> registry = new MappedRegistry<>(Registries.BIOME, Lifecycle.stable());
		MobSpawnSettings.Builder common = new MobSpawnSettings.Builder().addSpawn(MobCategory.MONSTER, 3, new SpawnerData(EntityType.ENDERMITE, 1, 4))
				.addSpawn(MobCategory.MONSTER, 1, new SpawnerData(EntityType.BLAZE, 2, 3)).addSpawn(MobCategory.AMBIENT, 1, new SpawnerData(EntityType.BAT, 2, 8));
		// as in the two biomes of the Nether that keep a distance between mobs
		MobSpawnSettings.Builder apart = new MobSpawnSettings.Builder().addSpawn(MobCategory.MONSTER, 1, new SpawnerData(EntityType.ENDERMITE, 1, 4))
				.addSpawn(MobCategory.AMBIENT, 1, new SpawnerData(EntityType.BAT, 1, 1)).addMobCharge(EntityType.ENDERMITE, 0.7, 0.15);

		for (MobSpawnSettings settings : List.of(common.build(), apart.build())) {
			Biome biome = new Biome.BiomeBuilder().hasPrecipitation(false).temperature(1).downfall(0).generationSettings(BiomeGenerationSettings.EMPTY).mobSpawnSettings(settings)
					.specialEffects(new BiomeSpecialEffects.Builder().fogColor(0).waterColor(0).waterFogColor(0).skyColor(0).build()).build();
			BIOMES.add(registry.register(ResourceKey.create(Registries.BIOME, ResourceLocation.withDefaultNamespace("b" + BIOMES.size())), biome, RegistrationInfo.BUILT_IN));
		}

		registry.freeze();
		for (Holder<Biome> biome : BIOMES) bindTags(biome, List.of());
	}

	private static void bindTags(Holder<?> holder, List<?> tags) throws ReflectiveOperationException {
		Method bind = Holder.Reference.class.getDeclaredMethod("bindTags", Collection.class);
		bind.setAccessible(true);
		bind.invoke(holder, tags);
	}

	private static <T> T withoutConstructor(Class<T> type) {
		try {
			return type.cast(UNSAFE.allocateInstance(type));
		} catch (InstantiationException e) {
			throw new LinkageError(e.getMessage(), e);
		}
	}

	private static void set(Class<?> type, String name, Object owner, Object value) {
		try {
			Field field = type.getDeclaredField(name);
			field.setAccessible(true);
			field.set(owner, value);
		} catch (ReflectiveOperationException e) {
			throw new LinkageError(name, e);
		}
	}

	/**
	 * @param isOneArea whether all places count as one area
	 * @param hasCharges whether in some chunks mobs keep a distance
	 */
	static SpawnLevel create(long seed, boolean isOneArea, boolean hasCharges) {
		Random random = new Random(seed);
		SpawnLevel level = withoutConstructor(SpawnLevel.class);
		level.luck = new LevelLuck();
		level.luck.level = level;
		set(Level.class, "random", level, level.luck);
		set(ServerLevel.class, "server", level, withoutConstructor(DedicatedServer.class));
		level.border = new WorldBorder();
		level.respawn = new LevelData.RespawnData(GlobalPos.of(Level.OVERWORLD, new BlockPos(20, 0, 20)), 0, 0);
		level.mobs = Collections.synchronizedList(new ArrayList<>());
		level.source = withoutConstructor(Chunks.class);
		level.source.generator = withoutConstructor(Lists.class);
		level.source.all = new HashMap<>();
		level.biomes = new BiomeManager((x, y, z) -> level.getChunk(x >> 2, z >> 2) == null ? BIOMES.get(0) : level.getChunk(x >> 2, z >> 2).getNoiseBiome(x, y, z), 42);
		level.players = new ArrayList<>();
		level.order = new ArrayList<>();
		level.walk = level.makeWalk();
		Land land = new Land();
		level.ground = new LevelGround(level, land);
		Cell first = null;

		for (int place = 0; place < PLACES; place++) {
			int firstX = place % 2 * DISTANCE, firstZ = place / 2 * DISTANCE;
			level.players.add(Somebody.at(place + 1, firstX * 16 + WIDTH * 8, 0, firstZ * 16 + WIDTH * 8));

			for (int i = 0; i < WIDTH * WIDTH; i++) {
				Chunk chunk = level.makeChunk(new ChunkPos(firstX + i % WIDTH, firstZ + i / WIDTH), random, hasCharges);
				Cell cell = land.join(chunk.getPos().x, chunk.getPos().z, chunk);
				if (first == null) first = cell;
				chunk.weft$setCell(isOneArea ? first : cell);
				level.order.add(chunk);
				level.source.all.put(chunk.getPos().toLong(), chunk);
			}
		}

		ChunkMap chunks = withoutConstructor(Map_.class);
		((Map_) chunks).players = level.players;
		set(ServerChunkCache.class, "chunkMap", level.source, chunks);
		level.ground.searchAreas();
		return level;
	}

	private Chunk makeChunk(ChunkPos pos, Random random, boolean hasCharges) {
		IdMapper<Holder<Biome>> ids = new IdMapper<>();
		BIOMES.forEach(ids::add);
		LevelChunkSection[] sections = new LevelChunkSection[HEIGHT / 16];

		for (int i = 0; i < sections.length; i++) {
			sections[i] = new LevelChunkSection(new PalettedContainer<>(Blocks.AIR.defaultBlockState(), Strategy.createForBlockStates(Block.BLOCK_STATE_REGISTRY)),
					new PalettedContainer<>(BIOMES.get(hasCharges && pos.x % 8 >= 5 ? 1 : 0), Strategy.createForBiomes(ids)));
			if (i < sections.length - 1) fill(sections[i], random);
		}

		Chunk chunk = new Chunk(this, pos, sections);
		Heightmap.primeHeightmaps(chunk, EnumSet.of(Heightmap.Types.WORLD_SURFACE, Heightmap.Types.MOTION_BLOCKING));
		return chunk;
	}

	/** Floors of stone with room between them, and plants. */
	private static void fill(LevelChunkSection section, Random random) {
		for (int i = 0; i < 4096; i++) {
			if ((i >> 8) % 4 == 0 || random.nextInt(50) == 0) section.setBlockState(i & 15, i >> 8, i >> 4 & 15, Blocks.STONE.defaultBlockState(), false);
		}

		for (int i = 0; i < 40; i++) section.setBlockState(random.nextInt(16), random.nextInt(4) * 4 + 1, random.nextInt(16), Blocks.NETHER_WART.defaultBlockState(), false);
	}

	LevelGround ground() {
		return ground;
	}

	private static LegacyRandomSource luckNow(SpawnLevel level) {
		return Here.get() == null ? level.luck : Here.get().random();
	}

	/** What the level has if nobody works for an area. */
	void startTurn(long seed) {
		luck.setSeed(seed);
	}

	/** The state of the generator that the next question for a number gets. */
	long generator() {
		try {
			return ((Number) SEED.get(luckNow(this))).longValue();
		} catch (IllegalAccessException e) {
			throw new LinkageError(e.getMessage(), e);
		}
	}

	/** As in {@code mixin/spawnattempts}. */
	SpawnWalk walk() {
		Here here = Here.get();
		return here == null ? walk : here.spawnWalk(this::makeWalk);
	}

	@SuppressWarnings("unchecked")
	private SpawnWalk makeWalk() {
		try {
			Method mobsAt = NaturalSpawner.class.getDeclaredMethod("mobsAt", ServerLevel.class, StructureManager.class, ChunkGenerator.class, MobCategory.class, BlockPos.class, Holder.class);
			mobsAt.setAccessible(true);

			return new SpawnWalk(this, (level, structures, generator, category, pos, biome) -> {
				try {
					return (WeightedList<SpawnerData>) mobsAt.invoke(null, level, structures, generator, category, pos, biome);
				} catch (ReflectiveOperationException e) {
					throw new AssertionError(e);
				}
			});
		} catch (ReflectiveOperationException e) {
			throw new LinkageError(e.getMessage(), e);
		}
	}

	/** All plants, as one number for each chunk. */
	List<String> plants() {
		List<String> ret = new ArrayList<>();

		for (LevelChunk chunk : source.all.values()) {
			long hash = 0;

			for (LevelChunkSection section : chunk.getSections()) {
				for (int i = 0; i < 4096; i++) hash = hash * 31 + Block.getId(section.getBlockState(i & 15, i >> 8, i >> 4 & 15));
			}

			ret.add(chunk.getPos() + " " + hash);
		}

		Collections.sort(ret);
		return ret;
	}

	@Override
	public boolean addFreshEntity(Entity entity) {
		mobs.add(EntityType.getKey(entity.getType()) + " " + entity.position() + " " + entity.getYRot());
		return true;
	}

	@Override
	public boolean setBlock(BlockPos pos, BlockState state, int flags, int depth) {
		LevelChunk chunk = getChunk(pos.getX() >> 4, pos.getZ() >> 4);
		chunk.getSection(chunk.getSectionIndex(pos.getY())).setBlockState(pos.getX() & 15, pos.getY() & 15, pos.getZ() & 15, state);
		return true;
	}

	/** The game takes them from a field of the level. In an area it is one of the area, but not here. */
	@Override
	public BlockPos getBlockRandomPos(int x, int y, int z, int mask) {
		return new BlockPos(x + random.nextInt(16), y + (random.nextInt(16) & mask), z + random.nextInt(16));
	}

	@Override
	public MinecraftServer getServer() {
		return withoutConstructor(DedicatedServer.class);
	}

	@Override
	public boolean isRaining() {
		return isStorm;
	}

	@Override
	public boolean isThundering() {
		return isStorm;
	}

	@Override
	public FeatureFlagSet enabledFeatures() {
		return FeatureFlags.DEFAULT_FLAGS;
	}

	@Override
	public int getSeaLevel() {
		return 0;
	}

	@Override
	public Difficulty getDifficulty() {
		return Difficulty.NORMAL;
	}

	@Override
	public DifficultyInstance getCurrentDifficultyAt(BlockPos pos) {
		return new DifficultyInstance(Difficulty.NORMAL, 0, 0, 0);
	}

	@Override
	public int getMaxLocalRawBrightness(BlockPos pos) {
		return 0;
	}

	@Override
	public float getPathfindingCostFromLightLevels(BlockPos pos) {
		return 0;
	}

	@Override
	public List<VoxelShape> getEntityCollisions(@Nullable Entity entity, AABB box) {
		return List.of();
	}

	@Override
	public List<Entity> getEntities(@Nullable Entity entity, AABB box, Predicate<? super Entity> test) {
		return List.of();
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
		return source;
	}

	@Override
	public LevelChunk getChunk(int x, int z) {
		return source.getChunkNow(x, z);
	}

	@Override
	public BlockState getBlockState(BlockPos pos) {
		LevelChunk chunk = getChunk(pos.getX() >> 4, pos.getZ() >> 4);
		return chunk == null ? Blocks.VOID_AIR.defaultBlockState() : chunk.getBlockState(pos);
	}

	@Override
	public FluidState getFluidState(BlockPos pos) {
		return getBlockState(pos).getFluidState();
	}

	@Override
	public boolean canSpawnEntitiesInChunk(ChunkPos pos) {
		return getChunk(pos.x, pos.z) != null;
	}

	private static final class Chunks extends ServerChunkCache {
		private Map<Long, LevelChunk> all;
		private ChunkGenerator generator;

		private Chunks() {
			super(null, null, null, null, null, null, 0, 0, false, null, null);
		}

		@Override
		public ChunkGenerator getGenerator() {
			return generator;
		}

		@Override
		public @Nullable LevelChunk getChunkNow(int x, int z) {
			return all.get(ChunkPos.asLong(x, z));
		}

		@Override
		public boolean hasChunk(int x, int z) {
			return getChunkNow(x, z) != null;
		}

		@Override
		public @Nullable ChunkAccess getChunk(int x, int z, ChunkStatus status, boolean load) {
			return getChunkNow(x, z);
		}
	}

	private static final class Map_ extends ChunkMap {
		private List<ServerPlayer> players;

		private Map_() {
			super(null, null, null, null, null, null, null, null, null, null, null, 0, false);
		}

		@Override
		public List<ServerPlayer> getPlayersCloseForSpawning(ChunkPos chunk) {
			return players.stream().filter(player -> player.distanceToSqr(chunk.getMiddleBlockX(), 0, chunk.getMiddleBlockZ()) < 128 * 128).toList();
		}

		@Override
		public @Nullable DistanceManager getDistanceManager() {
			return null;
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

		private Somebody() {
			super(null, null, null, null);
		}

		static ServerPlayer at(int number, double x, double y, double z) {
			Somebody ret = withoutConstructor(Somebody.class);
			ret.setId(number);
			ret.x = x;
			ret.y = y;
			ret.z = z;
			return ret;
		}

		@Override
		public boolean isSpectator() {
			return false;
		}

		@Override
		public boolean isCreative() {
			return false;
		}

		@Override
		public double distanceToSqr(double toX, double toY, double toZ) {
			return (toX - x) * (toX - x) + (toY - y) * (toY - y) + (toZ - z) * (toZ - z);
		}
	}
}
