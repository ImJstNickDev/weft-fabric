/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.areas;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.IntPredicate;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;

import org.jetbrains.annotations.Nullable;

import net.minecraft.advancements.CriterionTrigger;
import net.minecraft.advancements.critereon.PlayerTrigger;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.PlayerAdvancements;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.Ticket;
import net.minecraft.server.level.TicketType;
import net.minecraft.util.AbortableIterationConsumer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Interaction;
import net.minecraft.world.entity.Marker;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiRecord;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.monster.Silverfish;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.TickingBlockEntity;
import net.minecraft.world.level.entity.EntitySection;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.level.entity.LevelEntityGetter;
import net.minecraft.world.level.entity.Visibility;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.ReadOnlyScoreInfo;
import net.minecraft.world.ticks.LevelChunkTicks;
import net.minecraft.world.ticks.ScheduledTick;
import net.minecraft.world.ticks.TickPriority;

/**
 * Entities in several areas of a {@link HollowLevel} that come, move, go, look for each other, take beds, join teams and leave
 * work for later, all at random. Each turn has its own random numbers, so the same seed gives the same crowd, whoever runs the
 * turns.
 */
final class Crowd implements Fork.Loop<Crowd.Member> {
	/** Areas are this many chunks apart. Each has two cells, so 8x4 chunks. */
	private static final int DISTANCE = 64;
	private static final int WIDTH = 8, DEPTH = 4, LOWEST = -3, SECTIONS = 7;
	private static final int IDS = 1_000_000;
	private static final int BEDS = 60, BELLS = 2, PLAYERS = 12;
	/** What takes only a moment is done up to so many times in a row, or the threads would hardly ever meet there. */
	private static final int OFTEN = 40;
	private static final TicketType[] TICKETS = {TicketType.ENDER_PEARL, TicketType.PORTAL};

	/** One turn, in the area with this number. */
	record Member(int area, int number, boolean isAlone) { }

	/** A block entity. */
	private record Ticker(int number, BlockPos pos) implements TickingBlockEntity {
		@Override
		public void tick() { }

		@Override
		public boolean isRemoved() {
			return false;
		}

		@Override
		public BlockPos getPos() {
			return pos;
		}

		@Override
		public String getType() {
			return "ticker";
		}
	}

	/** What belongs to one area. */
	private static final class Group {
		private final List<Entity> living = new ArrayList<>();
		private final List<Entity> gone = new ArrayList<>();
		private int made, work;
		/** Chunks in which something has changed, with a number for each. */
		private final Map<ChunkHolder, Integer> changed = new IdentityHashMap<>();
		private final List<PlayerAdvancements> players = Stream.generate(() -> HollowLevel.empty(PlayerAdvancements.class)).limit(PLAYERS).toList();
		private final List<BlockPos> takenBeds = new ArrayList<>();
		/** Everything that the turns of this area have found out, in their order. */
		private final List<String> seen = new ArrayList<>();
	}

	final HollowLevel level;
	private final Land land = new Land();
	private final LevelGround ground;
	private final long seed;
	/** One turn of so many has a late call. 0 for none. */
	private final int lateCalls;
	private final List<Group> groups = new ArrayList<>();
	/** Whoever has been in several areas. Changed only by turns that are alone. */
	private final Set<Entity> travellers = new HashSet<>();
	/** What came of the work for later: the tasks, and the scheduled ticks of blocks. */
	private final List<Integer> tasks = new ArrayList<>();
	private final List<BlockPos> ticks = new ArrayList<>();

	Crowd(Set<HollowLevel.Protection> protections, long seed, int areas, int lateCalls) {
		this.level = new HollowLevel(protections);
		this.seed = seed;
		this.lateCalls = lateCalls;
		ground = new LevelGround(level.level, land);

		for (int area = 0; area < areas; area++) {
			land.join(area * DISTANCE, 0, null);
			land.join(area * DISTANCE + (1 << Cell.SHIFT), 0, null);
			groups.add(new Group());
			openChunks(area * DISTANCE, new Random(seed + area));
		}

		land.refresh();
	}

	/** In some chunks entities have turns, in others players only see them, and in a few they are not there for anybody. All have beds. */
	private void openChunks(int firstX, Random luck) {
		for (int x = -3; x < WIDTH + 3; x++) {
			for (int z = -3; z < DEPTH + 3; z++) level.openPoints(firstX + x, z);
		}

		for (int i = 0; i < BEDS; i++) level.points.add(somewhere(firstX, luck), BuiltInRegistries.POINT_OF_INTEREST_TYPE.getOrThrow(i < BELLS ? PoiTypes.MEETING : PoiTypes.HOME));

		for (int x = 0; x < WIDTH; x++) {
			for (int z = 0; z < DEPTH; z++) {
				int kind = luck.nextInt(10);
				Visibility visibility = kind == 0 ? Visibility.HIDDEN : kind < 3 ? Visibility.TRACKED : Visibility.TICKING;
				level.entities.updateChunkStatus(new ChunkPos(firstX + x, z), visibility);
				level.ticks.addContainer(new ChunkPos(firstX + x, z), new LevelChunkTicks<>());
			}
		}
	}

	/** One loop over so many turns, a few of which have to be alone. */
	void run(Fork.Form form, int turns) {
		Here.startGame();
		Random luck = new Random(seed);
		List<Member> members = new ArrayList<>();
		for (int i = 0; i < turns; i++) members.add(new Member(luck.nextInt(groups.size()), i, luck.nextInt(60) == 0));

		ground.searchAreas();
		new Fork<>(ground, form, this, members).run();
		level.tasks.runAll();
		for (int time = 0; time < 20; time++) level.ticks.tick(time, 1 << 16, (pos, block) -> ticks.add(pos));
	}

	@Override
	public Area areaOf(Member member) {
		return land.cellAt(member.area * DISTANCE, 0).area;
	}

	@Override
	public boolean isUnknown(Member member) {
		return false;
	}

	@Override
	public Fork.When ask(Member member, Area area) {
		return member.isAlone ? Fork.When.LAST : Fork.When.BESIDE;
	}

	@Override
	public void turn(Member member) {
		Random luck = new Random(seed * 31 + member.number);

		for (int steps = 1 + luck.nextInt(6); steps > 0; steps--) act(member.area, luck);

		if (member.isAlone) {
			int other = luck.nextInt(groups.size());
			act(other, luck);
			emigrate(groups.get(member.area), other, luck);
		}

		if (lateCalls > 0 && luck.nextInt(lateCalls) == 0) {
			Here.get().callAtRest(() -> {
				act(member.area, luck);
				return null;
			});
			act(member.area, luck);
		}
	}

	private void act(int area, Random luck) {
		Group group = groups.get(area);
		Entity own = group.living.isEmpty() ? null : group.living.get(luck.nextInt(group.living.size()));

		switch (luck.nextInt(22)) {
		case 0, 1, 2 -> come(area, luck);
		case 3, 4, 5 -> {
			if (own != null) place(own, area, luck);
		}
		case 6, 7 -> leave(group, own, luck);
		case 8 -> group.seen.add("near " + near(area, luck));
		case 9 -> group.seen.add("all " + all(area, luck));
		case 10 -> group.seen.add("known " + known(group, own, luck));
		case 11 -> group.seen.add("chunk " + chunk(area, luck));
		case 12 -> group.seen.add("walking " + walking(area));
		case 13, 14 -> {
			for (int i = luck.nextInt(OFTEN); i >= 0; i--) group.seen.add("criteria " + criteria(group, luck));
		}
		case 15, 16 -> {
			for (int i = own == null ? -1 : luck.nextInt(OFTEN); i >= 0; i--) group.seen.add("score " + score(own, luck));
		}
		case 17, 18 -> group.seen.add("bed " + bed(area, luck));
		default -> leaveWork(area, luck);
		}
	}

	private static BlockPos somewhere(int firstX, Random luck) {
		return new BlockPos(16 * firstX + luck.nextInt(16 * WIDTH), 16 * LOWEST + luck.nextInt(16 * SECTIONS), luck.nextInt(16 * DEPTH));
	}

	/** Nobody asks for any of this before all stand. */
	private void leaveWork(int area, Random luck) {
		Group group = groups.get(area);
		BlockPos pos = somewhere(area * DISTANCE, luck);
		int number = area * IDS + group.work++;

		switch (luck.nextInt(12)) {
		case 0 -> level.level.blockEvent(pos, Blocks.NOTE_BLOCK, number, 0);
		case 1 -> level.level.addBlockEntityTicker(new Ticker(number, pos));
		case 2, 3, 4 -> {
			for (int i = luck.nextInt(OFTEN); i >= 0; i--) level.ticks.schedule(new ScheduledTick<Block>(Blocks.STONE, somewhere(area * DISTANCE, luck), luck.nextInt(20), TickPriority.values()[luck.nextInt(7)], area * IDS + group.work++));
		}
		case 5 -> level.ticks.clearArea(new BoundingBox(pos).inflatedBy(40));
		case 6 -> level.unsavedChunks().add(ChunkPos.asLong(pos));
		case 7 -> {
			for (int i = luck.nextInt(OFTEN); i >= 0; i--) {
				ChunkHolder holder = HollowLevel.empty(ChunkHolder.class);
				group.changed.put(holder, area * IDS + group.changed.size());
				level.changedChunks().add(holder);
			}
		}
		case 8, 9, 10 -> {
			for (int i = luck.nextInt(OFTEN); i >= 0; i--) {
				long chunk = ChunkPos.asLong(area * DISTANCE + luck.nextInt(WIDTH), luck.nextInt(DEPTH));
				Ticket ticket = new Ticket(TICKETS[luck.nextInt(2)], 30);

				if (luck.nextInt(3) == 0) {
					level.tickets.addTicket(chunk, ticket);
				} else {
					level.tickets.removeTicket(chunk, ticket);
				}
			}
		}
		default -> level.tasks.schedule(() -> tasks.add(number));
		}
	}

	/** Who would look for another path after a block has changed. */
	private List<Integer> walking(int area) {
		List<Integer> found = new ArrayList<>();

		for (Mob mob : level.navigatingMobs()) {
			if (isIn(mob, area)) found.add(mob.getId());
		}

		return found.stream().sorted().toList();
	}

	private int criteria(Group group, Random luck) {
		PlayerAdvancements player = group.players.get(luck.nextInt(PLAYERS));
		CriterionTrigger.Listener<PlayerTrigger.TriggerInstance> listener = new CriterionTrigger.Listener<>(null, null, "criterion " + luck.nextInt(3));

		switch (luck.nextInt(5)) {
		case 0, 1 -> level.trigger.removePlayerListeners(player);
		case 2 -> level.trigger.removePlayerListener(player, listener);
		default -> level.trigger.addPlayerListener(player, listener);
		}

		Set<?> listeners = level.criteria().get(player);
		return listeners == null ? 0 : listeners.size();
	}

	private String score(Entity own, Random luck) {
		String name = own.getScoreboardName();

		switch (luck.nextInt(4)) {
		case 0 -> level.scoreboard.removePlayerFromTeam(name);
		case 1 -> level.scoreboard.getOrCreatePlayerScore(own, level.objective).add(1);
		default -> level.scoreboard.addPlayerToTeam(name, level.teams.get(luck.nextInt(level.teams.size())));
		}

		PlayerTeam team = level.scoreboard.getPlayersTeam(name);
		ReadOnlyScoreInfo score = level.scoreboard.getPlayerScoreInfo(own, level.objective);
		return (team == null ? "no team" : team.getName()) + ' ' + (score == null ? "no score" : score.value());
	}

	/** Looks for beds in the order of the game, takes one or gives one back. */
	private String bed(int area, Random luck) {
		BlockPos pos = somewhere(area * DISTANCE, luck);
		List<BlockPos> taken = groups.get(area).takenBeds;
		PoiManager.Occupancy occupancy = PoiManager.Occupancy.values()[luck.nextInt(3)];

		return switch (luck.nextInt(7)) {
		case 0 -> level.points.getInRange(type -> true, pos, 32, occupancy).map(PoiRecord::getPos).toList().toString();
		case 1 -> level.points.findClosest(type -> true, pos, 32, occupancy).toString();
		case 2 -> String.valueOf(Math.min(6, level.points.sectionsToVillage(SectionPos.of(pos)))); // both 6 and 7 say that there is none, and which of them depends on who has asked before
		case 3, 4 -> taken.isEmpty() ? "none" : "back " + level.points.release(taken.remove(luck.nextInt(taken.size())));
		default -> {
			Optional<BlockPos> bed = level.points.take(type -> true, (type, at) -> at.getX() % 3 != 0, pos, 32);
			bed.ifPresent(taken::add);
			yield "taken " + bed;
		}
		};
	}

	private void come(int area, Random luck) {
		Group group = groups.get(area);
		int number = group.made++;
		Entity entity = switch (luck.nextInt(3)) {
		case 0 -> new Marker(EntityType.MARKER, level.level);
		case 1 -> new Interaction(EntityType.INTERACTION, level.level);
		default -> new Silverfish(EntityType.SILVERFISH, level.level);
		};
		entity.setId(area * IDS + number);
		entity.setUUID(new UUID(area, number));
		place(entity, area, luck);
		if (!level.entities.addNewEntity(entity)) throw new AssertionError("refused " + entity);
		group.living.add(entity);
	}

	private static void place(Entity entity, int area, Random luck) {
		entity.setPos(16 * (area * DISTANCE + luck.nextDouble(WIDTH)), 16 * (LOWEST + luck.nextDouble(SECTIONS)), luck.nextDouble(16 * DEPTH));
	}

	private static void leave(Group group, @Nullable Entity own, Random luck) {
		if (own == null) return;

		own.setRemoved(luck.nextBoolean() ? Entity.RemovalReason.DISCARDED : Entity.RemovalReason.UNLOADED_WITH_PLAYER);
		group.living.remove(own);
		group.gone.add(own);
	}

	/** Only in a turn that is alone: somebody walks over to another area. */
	private void emigrate(Group from, int to, Random luck) {
		if (from.living.isEmpty()) return;

		Entity traveller = from.living.remove(luck.nextInt(from.living.size()));
		place(traveller, to, luck);
		groups.get(to).living.add(traveller);
		if (from != groups.get(to)) travellers.add(traveller);
	}

	private LevelEntityGetter<Entity> getter() {
		return level.entities.getEntityGetter();
	}

	/** A broken table can have somebody again and again. */
	private static void addTo(List<Integer> found, Entity entity) {
		if (found.size() > 100_000) throw new IllegalStateException("a search without an end");
		found.add(entity.getId());
	}

	/** A search in a small or a wide box. */
	private List<Integer> near(int area, Random luck) {
		double x = 16 * (area * DISTANCE + luck.nextDouble(WIDTH)), y = 16 * (LOWEST + luck.nextDouble(SECTIONS)), z = luck.nextDouble(16 * DEPTH);
		AABB box = new AABB(x, y, z, x, y, z).inflate(luck.nextInt(4) == 0 ? 50 : 12);
		List<Integer> found = new ArrayList<>();

		if (luck.nextBoolean()) {
			getter().get(box, entity -> addTo(found, entity));
		} else {
			getter().get(EntityTypeTest.forClass(Mob.class), box, AbortableIterationConsumer.forConsumer(entity -> addTo(found, entity)));
		}

		return found;
	}

	/** What an area sees of itself when it goes through everything. Of other areas it may see less than vanilla would show. */
	private List<Integer> all(int area, Random luck) {
		List<Integer> found = new ArrayList<>();
		Consumer<Entity> add = entity -> {
			if (isIn(entity, area) && hasPlace(entity)) found.add(entity.getId());
		};

		if (luck.nextBoolean()) {
			getter().getAll().forEach(add);
		} else {
			getter().get(EntityTypeTest.forClass(Entity.class), AbortableIterationConsumer.forConsumer(add));
		}

		return found;
	}

	private static boolean isIn(Entity entity, int area) {
		return Math.floorDiv(entity.chunkPosition().x, DISTANCE) == area;
	}

	/** Whether it is certain who in this area came before the entity. If it has been in another area and there are late calls, it is not. */
	private boolean hasPlace(Entity entity) {
		return lateCalls == 0 || !travellers.contains(entity);
	}

	/** What the tables say about somebody who is there and about somebody who has left. */
	private String known(Group group, @Nullable Entity own, Random luck) {
		Entity gone = group.gone.isEmpty() ? null : group.gone.get(luck.nextInt(group.gone.size()));
		StringBuilder text = new StringBuilder();

		for (Entity entity : new Entity[] {own, gone}) {
			if (entity == null) continue;

			text.append(getter().get(entity.getId()) == entity).append(getter().get(entity.getUUID()) == entity)
					.append(level.ticking().contains(entity)).append(level.trackers().containsKey(entity.getId()))
					.append(level.trackers().get(entity.getId()) != null).append(level.trackers().keySet().contains(entity.getId()))
					.append(level.entities.isLoaded(entity.getUUID())).append(' ');
		}

		return text.toString();
	}

	/** The sections of a chunk, in the order in which they are saved. */
	private String chunk(int area, Random luck) {
		long chunk = ChunkPos.asLong(area * DISTANCE + luck.nextInt(WIDTH), luck.nextInt(DEPTH));
		List<String> found = new ArrayList<>();

		level.sections().getExistingSectionPositionsInChunk(chunk).forEach(section -> {
			EntitySection<Entity> known = level.sections().getSection(section);
			found.add(SectionPos.y(section) + ":" + (known == level.sectionTable().get(section)) + ids(known.getEntities()));
		});
		return found.toString();
	}

	private static String ids(Stream<Entity> entities) {
		return entities.map(entity -> String.valueOf(entity.getId())).toList().toString();
	}

	/** What the turns of each area have seen. */
	String describeViews() {
		StringBuilder text = new StringBuilder();
		for (Group group : groups) text.append("area\n").append(String.join("\n", group.seen)).append('\n');
		return text.toString();
	}

	/** Everything that is in the tables, in their order. */
	String describeTables() {
		StringBuilder text = new StringBuilder();
		List<Entity> ticking = new ArrayList<>();
		level.ticking().forEach(ticking::add);
		text.append("turns ").append(ids(ticking.stream())).append('\n');
		text.append("all ").append(ids(StreamSupport.stream(level.lookup().getAllEntities().spliterator(), false))).append(level.lookup().count()).append('\n');
		level.sectionTable().long2ObjectEntrySet().forEach(entry -> text.append("section ").append(entry.getLongKey()).append(ids(entry.getValue().getEntities())).append('\n'));
		text.append("sections ").append(level.sectionIds().longStream().boxed().toList()).append('\n');
		text.append("trackers ").append(new ArrayList<>(level.trackers().keySet())).append('\n');
		text.append("sizes ").append(level.sizes()).append('\n');
		return text.append(describeRest(area -> true)).toString();
	}

	/** The same for one area alone. The order between areas depends on the moment if there are late calls. */
	String describeTables(int area) {
		StringBuilder text = new StringBuilder();
		List<Entity> ticking = new ArrayList<>();
		level.ticking().forEach(ticking::add);
		text.append("turns ").append(ids(ticking.stream().filter(entity -> isIn(entity, area) && hasPlace(entity)))).append('\n');
		text.append("all ").append(ids(StreamSupport.stream(level.lookup().getAllEntities().spliterator(), false).filter(entity -> isIn(entity, area) && hasPlace(entity)))).append('\n');

		for (long section : level.sectionIds()) {
			if (Math.floorDiv(SectionPos.x(section), DISTANCE) == area) text.append("section ").append(section).append(ids(level.sectionTable().get(section).getEntities())).append('\n');
		}

		text.append("trackers ").append(level.trackers().keySet().intStream().filter(id -> level.lookup().getEntity(id) instanceof Entity entity && isIn(entity, area)).sorted().boxed().toList()).append('\n');
		return text.append(describeRest(one -> one == area)).toString();
	}

	/** The tables in which every entry names its area. They are in their order where the game asks for one. */
	private String describeRest(IntPredicate areas) {
		List<String> lines = new ArrayList<>();
		IntPredicate numbers = number -> areas.test(number / IDS);
		IntPredicate chunks = chunkX -> areas.test(Math.floorDiv(chunkX, DISTANCE));

		lines.add("block events " + level.blockEvents().stream().map(event -> event.paramA()).filter(numbers::test).toList());
		lines.add("tickers " + level.tickers().stream().map(ticker -> ((Ticker) ticker).number).filter(numbers::test).toList());
		lines.add("tasks " + tasks.stream().filter(numbers::test).toList());
		lines.add("ticks " + ticks.stream().filter(pos -> chunks.test(pos.getX() >> 4)).toList());
		lines.add("unsaved " + level.unsavedChunks().longStream().filter(chunk -> chunks.test(ChunkPos.getX(chunk))).boxed().toList());
		lines.add("changed " + groups.stream().flatMap(group -> group.changed.entrySet().stream()).filter(entry -> level.changedChunks().contains(entry.getKey())).map(Map.Entry::getValue).filter(numbers::test).sorted().toList()
				+ (level.changedChunks().size() == groups.stream().mapToInt(group -> group.changed.size()).sum()));
		lines.add("known " + level.knownUuids().stream().filter(id -> areas.test((int) id.getMostSignificantBits())).sorted().toList());
		lines.add("walking " + level.navigatingMobs().stream().map(Entity::getId).filter(numbers::test).sorted().toList());
		lines.add("scores " + level.scores().keySet().stream().filter(name -> areas.test((int) UUID.fromString(name).getMostSignificantBits())).sorted().toList());
		for (PlayerTeam team : level.teams) lines.add(team.getName() + ' ' + team.getPlayers().stream().filter(name -> areas.test((int) UUID.fromString(name).getMostSignificantBits())).sorted().toList());

		for (int area = 0; area < groups.size(); area++) {
			if (!areas.test(area)) continue;

			for (PlayerAdvancements player : groups.get(area).players) lines.add("criteria " + (level.criteria().get(player) instanceof Set<?> listeners ? listeners.size() : 0));
			level.points.getInSquare(type -> true, new BlockPos(16 * (area * DISTANCE + WIDTH / 2), 0, 16 * DEPTH / 2), 16 * WIDTH / 2, PoiManager.Occupancy.ANY).forEach(bed -> lines.add("bed " + bed.getPos() + bed.getFreeTickets()));

			for (int x = 0; x < WIDTH; x++) {
				for (int z = 0; z < DEPTH; z++) lines.add("tickets " + level.tickets.getTickets(ChunkPos.asLong(area * DISTANCE + x, z)));
			}
		}

		return String.join("\n", lines);
	}
}
