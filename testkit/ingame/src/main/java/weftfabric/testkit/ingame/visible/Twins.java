/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.ingame.visible;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Random;
import java.util.TreeMap;
import java.util.function.Consumer;
import java.util.function.IntPredicate;

import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.ints.IntList;
import it.unimi.dsi.fastutil.ints.IntSet;
import it.unimi.dsi.fastutil.objects.Reference2IntMap;
import it.unimi.dsi.fastutil.objects.ReferenceArrayList;
import weftfabric.runtime.watched.Watched;
import weftfabric.runtime.watched.WatchedLevel;
import weftfabric.testkit.ingame.mixin.WatchedEntitiesAccessor;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;

/**
 * Lets the same things happen in two copies of a world, at random. In the first the shortcut runs, in the second the
 * game asks every entity. At the end of each tick every client must have the same.
 */
final class Twins {
	/**
	 * In blocks. Entities also go where nothing is loaded. Players do not, because chunks would be loaded for them, and not
	 * at the same moment in both copies.
	 */
	private static final int PLAYER_AREA = 160;
	private static final int ENTITY_AREA = 340;
	private static final int PLAYERS = 5;
	private static final int ENTITIES = 380;
	private static final int FIRST_ENTITY = 500_000;
	private static final int CHECKED_EVERY = 250;
	/** From 0 to 16 chunks. The view distance of the players is at most 6. */
	private static final List<EntityType<?>> TYPES = List.of(
			EntityType.ARROW, EntityType.SNOWBALL, EntityType.ITEM, EntityType.EXPERIENCE_ORB, EntityType.EVOKER_FANGS, EntityType.SHULKER_BULLET,
			EntityType.PIG, EntityType.ARMOR_STAND, EntityType.OAK_BOAT, EntityType.BLOCK_DISPLAY, EntityType.END_CRYSTAL, EntityType.MARKER);

	private record Event(int perMille, Runnable action) { }

	private final List<Event> events = List.of(
			new Event(280, this::walk), new Event(60, this::look), new Event(40, this::push), new Event(25, this::teleport),
			new Event(8, this::dieOrRespawn), new Event(4, this::leave), new Event(15, this::changeGameMode), new Event(25, this::changeCamera),
			new Event(40, this::tickPlayer), new Event(12, this::changeClientDistance), new Event(3, this::changeServerDistance),
			new Event(120, this::sendChunks), new Event(40, this::tick), new Event(20, this::hide), new Event(10, this::failInTheMiddle),
			new Event(58, this::addOrRemove), new Event(30, this::ride), new Event(200, this::move), new Event(10, this::moveToTheEdge));

	private final Random random;
	private final Copy ours;
	private final Copy original;
	private final List<String> history = new ArrayList<>();
	private int nextEntity = FIRST_ENTITY;
	private long packets;
	private long appeared;
	private long disappeared;

	/** Something that the players would see differently. */
	static final class Difference extends RuntimeException {
		Difference(String message) {
			super(message);
		}
	}

	Twins(long seed, Copy ours, Copy original) {
		random = new Random(seed);
		this.ours = ours;
		this.original = original;
	}

	String run(int steps) {
		for (int i = 0; i < ENTITIES; i++) add();

		for (int step = 1; step <= steps; step++) {
			try {
				happen();
				comparePackets();
				if (step % CHECKED_EVERY == 0) checkIndices();
			} catch (RuntimeException e) {
				throw new Difference("step " + step + ": " + e.getMessage() + "\nafter " + String.join("\n      ", history));
			}
		}

		end();
		return packets + " packets in " + steps + " steps, " + appeared + " times something appeared and " + disappeared + " times it disappeared";
	}

	private void happen() {
		int dice = random.nextInt(1000);

		for (Event event : events) {
			dice -= event.perMille;

			if (dice < 0) {
				event.action.run();
				return;
			}
		}

		throw new AssertionError("the events must add up to 1000");
	}

	/** Runs the same in both copies. */
	private void both(String what, Consumer<Copy> action) {
		note(what);
		boolean hasFailed = fails(ours, action);
		if (fails(original, action) != hasFailed) throw new Difference("the error of the mod comes only in one copy");
	}

	private void note(String what) {
		if (history.size() == 8) history.removeFirst();
		history.add(what);
	}

	private static boolean fails(Copy copy, Consumer<Copy> action) {
		try {
			action.accept(copy);
			return false;
		} catch (Errors.Wanted e) {
			return true;
		}
	}

	/** What does not wait for the tick has to come at once and in the same order. */
	private void comparePackets() {
		for (int number = 0; number < PLAYERS; number++) {
			Client client = ours.clients[number];
			if (client == null) continue;
			List<String> received = client.received;
			List<String> expected = original.clients[number].received;

			if (!received.equals(expected)) {
				int place = 0;
				while (place < Math.min(received.size(), expected.size()) && received.get(place).equals(expected.get(place))) place++;
				throw new Difference("client " + number + " should get " + from(expected, place) + " but gets " + from(received, place));
			}

			received.clear();
			expected.clear();
		}
	}

	private static String from(List<String> packets, int place) {
		return packets.subList(place, Math.min(packets.size(), place + 6)) + " (" + (packets.size() - place) + " packets)";
	}

	/** At the end of a tick every client has to know the same about the same entities, and the server has to believe that it does. */
	private void compareScreens() {
		for (int number = 0; number < PLAYERS; number++) {
			Client client = ours.clients[number];
			if (client == null) continue;

			for (Copy copy : List.of(ours, original)) {
				IntSet shown = copy.clients[number].shown.keySet();
				IntSet seen = copy.seenBy(number);
				if (!shown.equals(seen)) throw new Difference("the screen of " + copy.name + number + " shows " + shown + " and not " + seen);
			}

			var expected = original.clients[number].shown;
			if (!client.shown.keySet().equals(expected.keySet())) throw new Difference("client " + number + " should have " + expected.keySet() + " but has " + client.shown.keySet());

			for (int id : expected.keySet()) {
				Map<String, Object> known = client.shown.get(id);
				if (known.equals(expected.get(id)) || knowsBetter(known, expected.get(id), ours.find(id))) continue;
				throw new Difference("client " + number + " should know about " + id + " " + expected.get(id) + " but knows " + known);
			}

			packets += client.packets;
			appeared += client.appeared;
			disappeared += client.disappeared;
			client.packets = client.appeared = client.disappeared = 0;
		}
	}

	/**
	 * Somebody gets on, a player begins to see the vehicle, and the other one gets off again, all between two ticks: in the game this
	 * player goes on seeing him ride. With one look per tick he sees what is true. The place of somebody who rides is never sent: his
	 * client works it out from the vehicle, and until he gets off it has the one from the moment when he appeared.
	 */
	private static boolean knowsBetter(Map<String, Object> known, Map<String, Object> expected, Entity entity) {
		Map<String, Object> rest = new TreeMap<>(known);
		Map<String, Object> expectedRest = new TreeMap<>(expected);
		String passengers = Client.passengers(entity.getPassengers().stream().mapToInt(Entity::getId).toArray());

		if (Objects.equals(known.get(Client.PASSENGERS), passengers)) {
			rest.remove(Client.PASSENGERS);
			expectedRest.remove(Client.PASSENGERS);
		}

		if (entity.isPassenger()) {
			rest.remove(Client.PLACE);
			expectedRest.remove(Client.PLACE);
		}

		return rest.equals(expectedRest);
	}

	private void checkIndices() {
		for (ServerLevel level : ours.levels) checkIndex(level);
	}

	private void checkIndex(ServerLevel level) {
		WatchedEntitiesAccessor index = index(level);
		int count = 0;

		for (ReferenceArrayList<Watched> here : index.ingame$chunks().values()) {
			if (here.isEmpty()) throw new Difference("an empty list is kept");
			count += here.size();
		}

		for (var tracked : level.getChunkSource().chunkMap.entityMap.values()) {
			ReferenceArrayList<Watched> here = index.ingame$chunks().get(tracked.entity.chunkPosition().toLong());
			if (here == null || !here.contains((Object) tracked)) throw new Difference(tracked.entity + " is kept in the wrong chunk");
			count--;
		}

		if (count != 0) throw new Difference(count + " entities are kept without reason");

		for (Reference2IntMap.Entry<Object> entry : index.ingame$seen().reference2IntEntrySet()) {
			if (level.players().stream().noneMatch(player -> player.connection == entry.getKey())) throw new Difference("a player who is not there is kept");
		}

		for (ServerPlayer player : level.players()) {
			long seen = level.getChunkSource().chunkMap.entityMap.values().stream().filter(tracked -> tracked.seenBy.contains(player.connection)).count();
			if (index.ingame$seen().getInt(player.connection) != seen) throw new Difference("the count of what a player sees is wrong");
		}
	}

	private static WatchedEntitiesAccessor index(ServerLevel level) {
		return (WatchedEntitiesAccessor) (Object) ((WatchedLevel) level.getChunkSource().chunkMap).weft$watchedEntities();
	}

	/** Lets everybody and everything leave. Then nothing may be kept. */
	private void end() {
		for (int number = 0; number < PLAYERS; number++) {
			int player = number;
			if (original.clients[player] != null) both("end", copy -> copy.leave(player));
		}

		for (int id : ids(id -> true)) both("end", copy -> copy.remove(id, Entity.RemovalReason.DISCARDED));

		for (ServerLevel level : ours.levels) {
			if (!index(level).ingame$chunks().isEmpty() || !index(level).ingame$seen().isEmpty()) throw new Difference("something is kept for ever");
		}
	}

	// players

	/** Returns somebody who is there and alive, or -1. Whoever is missing may come back. */
	private int player() {
		int number = random.nextInt(PLAYERS);
		Client client = original.clients[number];

		if (client == null) {
			int level = level();
			Vec3 place = playerPlace();
			int distance = 2 + random.nextInt(8);
			both("join " + number, copy -> copy.join(number, level, place, distance));
			return -1;
		}

		return client.player.isRemoved() ? -1 : number;
	}

	private ServerPlayer body(int number) {
		return original.clients[number].player;
	}

	private void walk() {
		int number = player();
		if (number < 0) return;
		Vec3 from = body(number).position();
		double far = random.nextInt(4) == 0 ? 6 : 1; // the server does not believe much more
		Vec3 to = inside(from.add(spread(far), spread(Math.min(far, 3)), spread(far)), PLAYER_AREA);
		Vec3 place = random.nextInt(20) == 0 ? new Vec3(Math.round(to.x / 16) * 16, to.y, to.z) : to; // exactly between two chunks
		float yaw = random.nextFloat() * 360;
		both("walk " + number + " to " + place, copy -> copy.walk(number, place, yaw));
	}

	private void look() {
		int number = player();
		if (number < 0) return;
		Vec3 place = body(number).position();
		both("look " + number, copy -> copy.walk(number, place, 90));
	}

	private void push() {
		int number = player();
		if (number < 0) return;
		Vec3 place = inside(body(number).position().add(spread(20), 0, spread(20)), PLAYER_AREA);
		both("push " + number + " to " + place, copy -> copy.push(number, place));
	}

	private void teleport() {
		int number = player();
		if (number < 0) return;
		int level = random.nextInt(3) == 0 ? level() : original.levelOf(body(number));
		Vec3 place = playerPlace();
		boolean endsCamera = random.nextBoolean();
		both("teleport " + number + " to " + level + place, copy -> copy.teleport(number, level, place, endsCamera));
	}

	private void dieOrRespawn() {
		int number = random.nextInt(PLAYERS);
		if (original.clients[number] == null) return;

		if (body(number).isDeadOrDying()) {
			int level = level();
			Vec3 place = playerPlace();
			both("respawn " + number, copy -> copy.respawn(number, level, place));
		} else {
			boolean isGone = random.nextBoolean();
			both("die " + number, copy -> copy.die(number, isGone));
		}
	}

	private void leave() {
		int number = random.nextInt(PLAYERS);
		if (original.clients[number] != null) both("leave " + number, copy -> copy.leave(number));
	}

	private void changeGameMode() {
		int number = player();
		if (number < 0) return;
		GameType mode = body(number).isSpectator() ? GameType.SURVIVAL : random.nextInt(3) == 0 ? GameType.CREATIVE : GameType.SPECTATOR;
		both(mode + " " + number, copy -> copy.setGameMode(number, mode));
	}

	/** Spectators look through the eyes of others. */
	private void changeCamera() {
		int number = player();
		if (number < 0 || !body(number).isSpectator()) return;
		int id = anything(number);
		if (id >= 0 && isLoaded(original.find(id))) both("camera " + number + " in " + id, copy -> copy.setCamera(number, id));
	}

	/** Only for spectators, they are moved with their camera. */
	private void tickPlayer() {
		for (int i = 0; i < PLAYERS; i++) {
			int number = i;
			if (original.clients[number] == null || body(number).isRemoved()) continue;
			Entity camera = body(number).getCamera();
			if (camera != body(number) && isLoaded(camera)) both("tick " + number, copy -> copy.tickPlayer(number));
		}
	}

	private void changeClientDistance() {
		int number = player();
		if (number < 0) return;
		int distance = 2 + random.nextInt(8);
		both("client distance " + number + ": " + distance, copy -> copy.setOptions(number, distance));
	}

	private void changeServerDistance() {
		int distance = 2 + random.nextInt(5);
		both("server distance " + distance, copy -> { }); // one server for both
		ours.setViewDistance(distance);
	}

	private void sendChunks() {
		int number = player();
		if (number < 0) return;
		float rate = random.nextInt(4) == 0 ? 64 : random.nextFloat() * 20;

		both("chunks " + number, copy -> {
			copy.sendChunks(number);
			copy.acknowledgeChunks(number, rate);
		});
	}

	private void tick() {
		tickWithoutLook();
		compareScreens();
	}

	private void tickWithoutLook() {
		List<IntList> moved = ours.levels.stream().map(level -> {
			IntList ret = new IntArrayList();
			index(level).ingame$moved().forEach(player -> ret.add(player.getId() - Copy.FIRST_PLAYER));
			return ret;
		}).toList();

		both("tick", copy -> {
			for (int level = 0; level < moved.size() && copy == original; level++) copy.askAgain(level, moved.get(level));
			copy.tick();
		});
	}

	// what they see

	private void hide() {
		int number = player();
		if (number < 0) return;
		int id = anything(number);
		if (id >= 0) both("hide " + id + " from " + number, copy -> { });
		if (id >= 0) Scene.switchHidden(id, Copy.FIRST_PLAYER + number);
	}

	/**
	 * Lets a few things disappear that the player sees. When they come back, a mod has an error at one of them. The others
	 * have to come with the next step at the latest.
	 */
	private void failInTheMiddle() {
		int number = player();
		if (number < 0) return;
		IntArrayList ids = new IntArrayList(original.seenBy(number));
		if (ids.isEmpty()) return;
		Collections.shuffle(ids, random);
		if (ids.size() > 6) ids.size(6);
		Vec3 place = body(number).position();
		switchAll(number, ids);
		tick();
		Errors.failAt(ids.getInt(0), Copy.FIRST_PLAYER + number);
		switchAll(number, ids);
		tickWithoutLook();
		Errors.failAt(-1, -1);
		both("look " + number, copy -> copy.walk(number, place, 90));
		tick();
	}

	/** Hides the things from the player or shows them again, and lets it look. The error comes now in one copy and in the tick in the other. */
	private void switchAll(int number, IntList ids) {
		ids.forEach((int id) -> Scene.switchHidden(id, Copy.FIRST_PLAYER + number));
		Vec3 place = body(number).position();
		note("look " + number + " after a change of " + ids);
		fails(ours, copy -> copy.walk(number, place, 90));
		fails(original, copy -> copy.walk(number, place, 90));
	}

	private void addOrRemove() {
		if (original.entities.size() < ENTITIES && random.nextInt(5) != 0) {
			add();
			return;
		}

		IntList all = ids(id -> true);
		int id = all.getInt(random.nextInt(all.size()));
		Entity.RemovalReason reason = Entity.RemovalReason.values()[random.nextInt(Entity.RemovalReason.values().length)];
		both("remove " + id + " as " + reason, copy -> copy.remove(id, reason));
	}

	private void add() {
		int id = nextEntity++;
		EntityType<?> type = TYPES.get(random.nextInt(TYPES.size()));
		int level = level();
		Vec3 place = entityPlace();
		boolean fails = random.nextInt(10) == 0;
		if (fails) Errors.failAt(id, -1);
		both("add " + id + " " + type.toShortString() + " to " + level + place + (fails ? " with an error" : ""), copy -> copy.spawn(id, type, level, place));
		Errors.failAt(-1, -1);
	}

	private void ride() {
		boolean isPlayer = random.nextInt(3) == 0;
		IntList all = ids(id -> true);
		int number = isPlayer ? player() : -1;
		if (isPlayer && number < 0) return;
		int rider = isPlayer ? Copy.FIRST_PLAYER + number : all.getInt(random.nextInt(all.size()));
		Entity body = original.find(rider);

		if (body.isPassenger()) {
			both("stand " + rider, copy -> copy.stand(rider));
			return;
		}

		boolean staysNear = carriesPlayer(body);
		IntList near = ids(id -> id != rider && original.entities.get(id).level() == body.level() && (!staysNear || isLoaded(original.entities.get(id))));
		if (near.isEmpty()) return;
		int vehicle = near.getInt(random.nextInt(near.size()));
		both("ride " + rider + " on " + vehicle, copy -> copy.ride(rider, vehicle));
	}

	private void move() {
		IntList all = ids(id -> true);
		int id = all.getInt(random.nextInt(all.size()));
		Entity vehicle = original.entities.get(id).getRootVehicle();
		int dice = random.nextInt(20);
		double far = dice < 6 ? 16 : 1;
		Vec3 to = dice == 0 ? entityPlace() : vehicle.position().add(spread(far), spread(1), spread(far));
		Vec3 place = inside(to, carriesPlayer(vehicle) ? PLAYER_AREA : ENTITY_AREA);
		both("move " + id + " to " + place, copy -> copy.move(id, place));
	}

	private static boolean carriesPlayer(Entity entity) {
		return entity.getSelfAndPassengers().anyMatch(ServerPlayer.class::isInstance);
	}

	private static boolean isLoaded(Entity entity) {
		return Math.max(Math.abs(entity.getX()), Math.abs(entity.getZ())) <= PLAYER_AREA;
	}

	/** Puts something exactly as far away as the player can see it. */
	private void moveToTheEdge() {
		int number = player();
		int id = number < 0 ? -1 : anything(number);
		if (id < FIRST_ENTITY || original.entities.get(id).isPassenger() || carriesPlayer(original.entities.get(id))) return;
		int range = original.range(id, number);
		Vec3 from = body(number).position();
		Vec3 place = from.add(random.nextBoolean() ? range : -range, 0, 0);
		both("move " + id + " to the edge, " + place, copy -> copy.move(id, place));
		both("look " + number, copy -> copy.walk(number, from, 90));
	}

	/** Returns something in the level of a player, mostly something that it sees, or -1. */
	private int anything(int number) {
		IntSet seen = original.seenBy(number);
		if (!seen.isEmpty() && random.nextInt(3) != 0) return new IntArrayList(seen).getInt(random.nextInt(seen.size()));
		IntList all = ids(id -> original.entities.get(id).level() == body(number).level());
		return all.isEmpty() ? -1 : all.getInt(random.nextInt(all.size()));
	}

	private IntList ids(IntPredicate wanted) {
		IntList ret = new IntArrayList();
		original.entities.keySet().intStream().filter(wanted).sorted().forEach(ret::add);
		return ret;
	}

	// places

	private int level() {
		return random.nextInt(4) == 0 ? 1 : 0;
	}

	private Vec3 playerPlace() {
		return new Vec3(spread(PLAYER_AREA), random.nextInt(-60, 300), spread(PLAYER_AREA));
	}

	/** Mostly somewhere around a player, sometimes exactly where its view ends. */
	private Vec3 entityPlace() {
		Client near = original.clients[random.nextInt(PLAYERS)];
		if (near == null || random.nextInt(3) == 0) return new Vec3(spread(ENTITY_AREA), random.nextInt(-60, 300), spread(ENTITY_AREA));
		Vec3 from = near.player.position();
		if (random.nextInt(8) == 0) return from.add(16 * random.nextInt(-7, 8), 0, 0);
		double far = random.nextInt(3) == 0 ? 130 : 50;
		return from.add(spread(far), spread(20), spread(far));
	}

	private double spread(double far) {
		return (random.nextDouble() * 2 - 1) * far;
	}

	private static Vec3 inside(Vec3 place, int area) {
		return new Vec3(Mth.clamp(place.x, -area, area), Mth.clamp(place.y, -60, 300), Mth.clamp(place.z, -area, area));
	}
}
