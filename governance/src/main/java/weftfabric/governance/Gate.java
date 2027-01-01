/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.governance;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfig;
import org.spongepowered.asm.mixin.throwables.MixinError;
import org.spongepowered.asm.mixin.transformer.IMixinTransformer;
import weftfabric.launch.Features;

import net.fabricmc.loader.impl.util.log.Log;

/**
 * Makes the final bytes of every class that a feature changes before anybody can load one of them, and takes back each
 * feature that did not arrive as a whole.
 *
 * <p>Taking back means that Mixin forgets the mixins of the feature, and that the classes are made a second time from the
 * bytes before mixins. A class that no other feature changes is left to the game, which then loads it in the usual way.
 *
 * <p>Everything here happens under the lock of the transformer. Mixin holds it too whenever it changes a class, so nobody
 * sees a feature that is only half decided. No class of the game may be loaded under it.
 */
final class Gate {
	/** A class that the JVM refuses, with the features that changed it. */
	record Invalid(String className, List<FeatureSwitch> features, LinkageError error) { }

	private final Plan plan;
	/** The final bytes until somebody loads the class. */
	private final Map<String, byte[]> prepared = new ConcurrentHashMap<>();
	/** Classes that have to be made, some of them again. */
	private final TreeSet<String> open = new TreeSet<>();
	private volatile IMixinConfig config;
	private volatile boolean decided;
	/** How long the decision took. */
	private long nanos;

	Gate(Plan plan) {
		this.plan = plan;
	}

	/** The registered mixin config of the runtime mod. */
	void setConfig(IMixinConfig config) {
		this.config = config;
	}

	/** True if this class can only be loaded after the decision. Many mods load classes before the game starts. */
	boolean isNeededFor(IMixinTransformer transformer, String className) {
		if (decided) return false;

		List<FeatureSwitch> changing = changing(className);
		if (changing.isEmpty()) return false;
		if (!Thread.holdsLock(transformer)) return true;

		// a mixin plugin loads it while Mixin or we are at work, so nothing can be decided now
		changing.forEach(feature -> switchOff(feature, "a mixin plugin loaded " + className + " too early"));
		return false;
	}

	/** Returns the final bytes if they are ready. They are handed out once, because a class is only defined once. */
	byte[] take(String className) {
		return prepared.remove(className);
	}

	private List<FeatureSwitch> changing(String className) {
		return plan.features().stream().filter(feature -> feature.isOn() && feature.targets.contains(className)).toList();
	}

	/** The order matters: while the feature is on, other threads wait for the decision instead of taking a prepared class. */
	private void switchOff(FeatureSwitch feature, String reason) {
		prepared.keySet().removeAll(feature.targets);
		open.addAll(feature.targets);
		feature.switchOff(reason);
		if (config != null) MixinEdits.detach(config, feature.mixinNames());
	}

	/**
	 * Decides about every feature, only the first call does something.
	 *
	 * @param files the classes as they are in the jars
	 * @param beforeMixins the classes as Mixin gets them
	 * @param result is told what is on before anybody can get one of the prepared classes
	 * @return every class that the JVM refused. The features behind them are off now
	 */
	List<Invalid> decide(IMixinTransformer transformer, ClassFiles.Source files, ClassFiles.Source beforeMixins, Consumer<Map<String, Features.State>> result) {
		synchronized (transformer) {
			if (decided) return List.of();

			long start = System.nanoTime();
			List<Invalid> refused = new ArrayList<>();

			try {
				checkBypassed(new ClassFiles(files));
				plan.features().stream().filter(FeatureSwitch::isOn).forEach(feature -> open.addAll(feature.targets));

				do {
					makeOpen(transformer, beforeMixins);
				} while (dropInvalid(transformer, beforeMixins, refused));
			} catch (IOException | RuntimeException | LinkageError e) {
				Log.error(Governance.LOG, "weft-fabric could not check its features, so all of them stay off", e);
				plan.features().forEach(feature -> switchOff(feature, "the check failed: " + e));
			}

			Map<String, Features.State> states = new HashMap<>();
			for (FeatureSwitch feature : plan.features()) states.put(feature.feature.name(), feature.choice().state());
			result.accept(states);
			nanos = System.nanoTime() - start;
			decided = true;
			return refused;
		}
	}

	long nanos() {
		return nanos;
	}

	private void checkBypassed(ClassFiles files) {
		List<ModMixin> others = plan.inventory().mixins.values().stream()
				.filter(mixin -> !mixin.mod().equals(Plan.RUNTIME_MOD))
				.map(plan.rules()::apply)
				.filter(Objects::nonNull)
				.toList();

		for (FeatureSwitch feature : plan.features()) {
			if (!feature.isOn()) continue;

			String name = feature.feature.skips();
			ClassNode skips = name == null ? null : files.find(name.replace('.', '/'));

			if (name != null && skips == null) {
				switchOff(feature, "there is no class " + name);
				continue;
			}

			feature.bypassed = Bypassed.find(skips, files, feature.mixins, others);
			if (feature.bypassed.conflicts().stream().anyMatch(conflict -> !plan.isReviewed(feature, conflict))) switchOff(feature, "other mods changed methods that it leaves out");
		}
	}

	private void makeOpen(IMixinTransformer transformer, ClassFiles.Source beforeMixins) throws IOException {
		while (!open.isEmpty()) {
			String className = open.pollFirst();
			prepared.remove(className);
			List<FeatureSwitch> changing = changing(className);
			if (!changing.isEmpty()) make(className, changing, transformer, beforeMixins.read(className));
		}
	}

	private void make(String className, List<FeatureSwitch> changing, IMixinTransformer transformer, byte[] beforeMixins) {
		if (beforeMixins == null) {
			changing.forEach(feature -> switchOff(feature, "there is no class " + className));
			return;
		}

		byte[] after;

		try {
			after = FinalPass.applyAll(transformer, className, beforeMixins);
		} catch (RuntimeException | LinkageError | MixinError e) {
			// what is wrong with one of ours is usually only logged, but one of another mod can fail because of what ours did before it
			Log.error(Governance.LOG, "weft-fabric: the mixins of " + className + " could not be applied", e);
			changing.forEach(feature -> switchOff(feature, "the mixins of " + className + " could not be applied, see the error above"));
			return;
		}

		prepared.put(className, after);
		FinalClass result = new FinalClass(ModMixin.parse(new ClassReader(after)));

		for (FeatureSwitch feature : changing) {
			List<String> problems = feature.mixins.stream().filter(mixin -> mixin.targets().contains(className)).flatMap(mixin -> result.problems(mixin).stream()).toList();
			if (!problems.isEmpty()) switchOff(feature, String.join("; ", problems));
		}
	}

	/** Returns true if a class was invalid. The others have to be checked again then, because some of them are made again. */
	private boolean dropInvalid(IMixinTransformer transformer, ClassFiles.Source beforeMixins, List<Invalid> refused) {
		// most of the classes need the same superclasses
		Map<String, byte[]> known = new HashMap<>();
		ClassFiles.Source others = name -> {
			if (!known.containsKey(name)) {
				byte[] file = beforeMixins.read(name);
				// Mixin invents some classes and makes its accessors public, both only when somebody loads them
				known.put(name, file == null || plan.inventory().mixins.containsKey(name) ? transformer.transformClassBytes(name, name, file) : file);
			}

			return known.get(name);
		};

		for (String name : new TreeSet<>(prepared.keySet())) {
			LinkageError error = TrialLoader.check(name, prepared.get(name), others);

			if (error instanceof VerifyError || error instanceof ClassFormatError) {
				Invalid invalid = new Invalid(name, changing(name), error);
				refused.add(invalid);
				invalid.features.forEach(feature -> switchOff(feature, "the JVM refuses " + name + " with its changes"));
				return true;
			}

			if (error != null) Log.warn(Governance.LOG, "weft-fabric could not check the code of " + name, error);
		}

		return false;
	}
}
