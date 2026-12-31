/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.governance;

import java.io.IOException;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentSkipListMap;
import java.util.concurrent.CopyOnWriteArrayList;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.util.Annotations;

import net.fabricmc.api.EnvType;
import net.fabricmc.loader.impl.transformer.EnvironmentStrippingData;

/** Every mixin that the mods bring along for a server, read before the first one is applied. */
final class Inventory {
	final CopyOnWriteArrayList<MixinConfigFile> configs = new CopyOnWriteArrayList<>();
	/** By class name. Mixins that only turn up while the server starts are added later, by any thread. */
	final Map<String, ModMixin> mixins = new ConcurrentSkipListMap<>();
	/** What could not be read. Mixin will complain about it too. */
	final List<String> problems = new CopyOnWriteArrayList<>();
	private final List<ModFiles> mods;
	private volatile boolean changed;

	Inventory(List<ModFiles> mods) {
		this.mods = mods;

		for (ModFiles mod : mods) {
			for (String config : mod.mixinConfigs()) {
				try {
					read(mod, config);
				} catch (IOException | RuntimeException e) {
					problems.add(mod.id() + ' ' + config + ": " + e);
				}
			}
		}
	}

	private void read(ModFiles mod, String configName) throws IOException {
		byte[] json = mod.read(configName);
		if (json == null) throw new IOException("no such file in the mod");

		MixinConfigFile config = MixinConfigFile.read(mod.id(), configName, json);
		Map<String, Map<String, String>> names = names(config);
		configs.add(config);

		for (String shortName : config.mixins()) {
			String name = config.packageName() + '.' + shortName;
			byte[] bytes = mod.readClass(name);
			ModMixin mixin = bytes == null ? null : ModMixin.read(config, names, readForServer(new ClassReader(bytes)));

			if (mixin != null) {
				mixins.put(name, mixin);
			} else {
				problems.add(mod.id() + ' ' + configName + ": no mixin class " + name);
			}
		}
	}

	/** The loader removes what only clients have before Mixin sees a class. */
	private static ClassNode readForServer(ClassReader reader) {
		EnvironmentStrippingData client = new EnvironmentStrippingData(Opcodes.ASM9, EnvType.SERVER.toString());
		reader.accept(client, ClassReader.SKIP_CODE);

		ClassNode ret = ModMixin.parse(reader);
		ret.interfaces.removeAll(client.getStripInterfaces());
		ret.fields.removeIf(field -> client.getStripFields().contains(field.name + field.desc));
		ret.methods.removeIf(method -> client.getStripMethods().contains(method.name + method.desc));
		return ret;
	}

	/**
	 * Takes in a mixin that no config file mentions, because a plugin or code of a mod adds it while the server starts.
	 * Returns false if the class is not a mixin at all.
	 */
	boolean addLate(ClassNode node) {
		if (Annotations.getInvisible(node, Mixin.class) == null) return false;

		String name = node.name.replace('/', '.');
		MixinConfigFile config = configs.stream()
				.filter(next -> name.startsWith(next.packageName() + '.'))
				.max(Comparator.comparingInt(next -> next.packageName().length()))
				.orElse(MixinConfigFile.UNKNOWN);
		configs.addIfAbsent(config);

		// the same as in the file of the mod, but without what must never count
		ClassWriter bytes = new ClassWriter(0);
		node.accept(bytes);

		try {
			mixins.put(name, ModMixin.read(config, names(config), ModMixin.parse(new ClassReader(bytes.toByteArray()))));
			changed = true;
			return true;
		} catch (IOException | RuntimeException e) {
			problems.add(config.mod() + ' ' + config.name() + ": " + name + ": " + e);
			return false;
		}
	}

	/** Often there are none: many build tools change the classes instead. */
	private Map<String, Map<String, String>> names(MixinConfigFile config) throws IOException {
		if (config.refmap() == null) return Map.of();

		for (ModFiles mod : mods) {
			byte[] refmap = mod.id().equals(config.mod()) ? mod.read(config.refmap()) : null;
			if (refmap != null) return MixinConfigFile.readRefmap(refmap);
		}

		return Map.of();
	}

	/** True if a mixin was added after the first report. */
	boolean isChanged() {
		return changed;
	}

	String text() {
		StringBuilder ret = new StringBuilder("""
				# Every mixin the mods apply on this server. weft-fabric writes this file at every start.
				# The digits in brackets are the start of the SHA-256 of a method: its code, the methods of the same mixin it uses,
				# all its annotations and the targets of the mixin.
				""");

		for (MixinConfigFile config : configs.stream().sorted(Comparator.comparing(MixinConfigFile::mod).thenComparing(MixinConfigFile::name)).toList()) {
			ret.append("\nmod ").append(config.mod()).append(", config ").append(config.name());
			ret.append(config.required() ? ", required" : ", optional").append(", injectors require ").append(config.defaultRequire());
			if (config.plugin() != null) ret.append(", plugin ").append(config.plugin());
			ret.append('\n');

			for (ModMixin mixin : mixins.values().stream().filter(mixin -> mixin.config().equals(config.name())).toList()) {
				ret.append('\t').append(mixin.name()).append(" -> ").append(String.join(", ", mixin.targets()));
				ret.append(" (").append(mixin.kind()).append(", priority ").append(mixin.priority()).append(")\n");
				mixin.interfaces().stream().sorted().forEach(added -> ret.append("\t\tadds interface ").append(added).append('\n'));
				mixin.fields().stream().sorted().forEach(added -> ret.append("\t\tadds field ").append(added).append('\n'));
				mixin.changes().stream().map(ModMixin.Change::toString).sorted().forEach(change -> ret.append("\t\t").append(change).append('\n'));
			}
		}

		return ret.toString();
	}
}
