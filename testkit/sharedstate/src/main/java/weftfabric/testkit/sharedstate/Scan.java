/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.sharedstate;

import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Predicate;
import java.util.stream.Collectors;

import org.objectweb.asm.Opcodes;
import weftfabric.testkit.sharedstate.Origin.Sources;

/** Reads all code that a turn can run and finds everything that somebody has to read and judge. */
final class Scan {
	/**
	 * What the scan starts with, all as names.
	 *
	 * @param turns methods that an area calls
	 * @param owners classes whose objects belong to one area, with everything that only they hold
	 * @param shared classes whose objects all areas use
	 */
	record Setup(Set<String> turns, Set<String> owners, Set<String> shared) {
		static final Setup GAME = new Setup(
				Set.of("net.minecraft.server.level.ServerLevel.lambda$tick$2", "net.minecraft.server.level.ServerChunkCache.tickSpawningChunk",
						"net.minecraft.server.level.ServerChunkCache.lambda$tickChunks$3"),
				Set.of("net.minecraft.world.entity.Entity", "net.minecraft.world.level.block.entity.BlockEntity", "net.minecraft.world.level.chunk.ChunkAccess"),
				Set.of("net.minecraft.server.level.ServerLevel", "net.minecraft.server.MinecraftServer"));
	}

	final Recording recording;
	final Names names;
	final Calls calls;
	final Walk walk;
	/** Methods that the scan cannot see through, and why. */
	final Map<MethodInfo, Set<String>> blind;
	private final Holders holders;
	private final Changes changes;
	private final Map<String, Finding> findings = new TreeMap<>();

	/** @param table what somebody has read already. It tells which static objects are empty and which lists always belong to one area. */
	Scan(Recording recording, Names names, Stops stops, Setup setup, Table table) {
		this.recording = recording;
		this.names = names;
		this.calls = new Calls(recording);
		Predicate<FieldInfo> isEmpty = field -> is(table, field, Table.Row::isEmpty);
		Functions functions = new Functions(recording, calls);
		this.walk = new Walk(recording, calls, functions, methods(setup.turns), stops::between);
		this.holders = new Holders(recording, new HeldTypes(recording, names, functions), classes(setup.owners), classes(setup.shared),
				field -> isEmpty.test(field) || stops.isNeverUsed(field.owner()));
		this.changes = new Changes(recording, calls, walk, holders, field -> is(table, field, Table.Row::isOwn));

		changes.writers().forEach(this::addField);
		changes.captured().forEach((captured, writers) -> {
			Finding finding = add(captured.in().owner, names.member(captured.in().name) + "()", "kept and changed by a lambda", writers);
			finding.code.add(captured.in());
		});
		this.blind = new BlindSpots(recording, calls, walk).found();
		blind.forEach((method, kinds) -> {
			kinds.forEach(kind -> add(method.owner, names.member(method.name) + "()", kind, Set.of(method)));
		});
		addHolders();

		for (ClassInfo info : recording.classes()) {
			info.fields.values().stream().filter(field -> field.isStatic() && isEmpty.test(field)).forEach(this::addEmpty);
		}
	}

	private boolean is(Table table, FieldInfo field, Predicate<Table.Row> wanted) {
		Table.Row row = table.find(names.of(field.owner().name), names.of(field));
		return row != null && wanted.test(row);
	}

	private Collection<MethodInfo> methods(Set<String> wanted) {
		List<MethodInfo> found = recording.classes().stream().flatMap(info -> info.methods.values().stream()).filter(method -> wanted.contains(names.of(method))).toList();
		if (found.size() < wanted.size()) throw new IllegalStateException("not all of these methods are in the recording: " + wanted);

		return found;
	}

	private Collection<ClassInfo> classes(Set<String> wanted) {
		List<ClassInfo> found = recording.classes().stream().filter(info -> wanted.contains(names.of(info.name))).toList();
		if (found.size() < wanted.size()) throw new IllegalStateException("not all of these classes are in the recording: " + wanted);

		return found;
	}

	/** A field of an entity, a block entity or a chunk needs no row: these belong to one area. The same goes for what only they hold. */
	private void addField(FieldInfo field, Set<MethodInfo> writers) {
		if (field.isStatic()) {
			add(field.owner(), names.of(field), "static field", writers);
		} else if (holders.isShared(field.owner())) {
			add(field.owner(), names.of(field), "field of a class whose objects can be shared", writers);
		}
	}

	/** The object is made once, by the code that runs when the class is loaded. */
	private void addEmpty(FieldInfo field) {
		MethodInfo start = field.owner().methods.get("<clinit>()V");
		if (start != null) add(field.owner(), names.of(field), "static field with an object that never changes", Set.of(start));
	}

	private Finding add(ClassInfo type, String member, String kind, Collection<MethodInfo> code) {
		Finding finding = findings.computeIfAbsent(names.of(type.name) + " " + member, key -> new Finding(names.of(type.name), member));
		finding.kinds.add(kind);
		finding.code.addAll(code);

		if (finding.path.isEmpty()) {
			finding.path = code.stream().filter(walk.reached()::contains).min(Comparator.comparingInt(walk::distance)).map(walk::path).orElse(List.of());
		}

		return finding;
	}

	/** Notes for each field which other fields the changed objects come from. */
	private void addHolders() {
		Places places = new Places(recording, calls, walk);

		for (MethodInfo method : walk.reached()) {
			for (Body.Write write : method.body == null ? List.<Body.Write>of() : method.body.writes) {
				if (!write.fresh() && write.object() != null) addHolders(recording.field(write.owner(), write.name()), places.of(method, write.object()));
			}
		}

		for (Walk.Change change : walk.changes()) {
			for (Origin origin : change.what().from) {
				FieldInfo field = origin instanceof Origin.Kept kept && (change.in().access & Opcodes.ACC_STATIC) == 0 ? recording.field(kept.owner(), kept.name()) : null;

				if (field != null && recording.allAbove(change.in().owner.name).contains(field.owner())) {
					addHolders(field, places.of(change.in(), new Sources(1, new Origin.Parameter(0))));
				}
			}
		}
	}

	private void addHolders(FieldInfo field, Set<FieldInfo> from) {
		Finding finding = field == null || field.isStatic() ? null : findings.get(names.of(field.owner().name) + " " + names.of(field));
		if (finding == null) return;

		finding.holders.addAll(from.stream().filter(holder -> holder.isStatic() || holders.isShared(holder.owner())).map(this::name).collect(Collectors.toSet()));
	}

	private String name(FieldInfo field) {
		return names.of(field.owner().name) + "#" + names.of(field);
	}

	/** In the order of their names. */
	Collection<Finding> findings() {
		return findings.values();
	}
}
