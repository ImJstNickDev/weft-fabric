/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.governance;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.MixinEnvironment;
import org.spongepowered.asm.mixin.Mixins;
import org.spongepowered.asm.mixin.transformer.Config;
import org.spongepowered.asm.mixin.transformer.IMixinTransformer;
import weftfabric.launch.Features;
import weftfabric.launch.LaunchHooks;

import net.fabricmc.loader.impl.FabricLoaderImpl;
import net.fabricmc.loader.impl.ModContainerImpl;
import net.fabricmc.loader.impl.launch.FabricLauncher;
import net.fabricmc.loader.impl.launch.FabricLauncherBase;
import net.fabricmc.loader.impl.util.log.Log;
import net.fabricmc.loader.impl.util.log.LogCategory;

/** Decides which mixins are applied and what the final code of the game looks like. */
public final class Governance extends LaunchHooks {
	static final LogCategory LOG = LogCategory.createCustom("weft-fabric");
	/** Exit codes with the usual meaning: an error in the program, an error in the configuration. */
	private static final int INVALID_CODE = 70, UNKNOWN_WORLD = 78;

	private Path server;
	private World world;
	/** Null if something went wrong before we could decide anything. Then we change nothing. */
	private Plan plan;
	private Gate gate;
	private long planNanos;
	/** Null until the game starts. */
	private volatile MissingClasses missingClasses;

	public Governance() { }

	@Override
	public void beforeMixinConfigs(FabricLoaderImpl loader) {
		start(Path.of(""), loader.getGameDir(), List.of(loader.getLaunchArguments(false)), loader.getModsInternal().stream().map(ModFiles::of).toList());
	}

	/** {@code game} is where the game runs, {@code server} has the mods and the config. Only --gameDir makes them different. */
	void start(Path game, Path server, List<String> gameArguments, List<ModFiles> mods) {
		long start = System.nanoTime();
		this.server = server;

		try {
			world = World.find(game, gameArguments);
			String refusal = world.check(server);
			if (refusal != null) stop(UNKNOWN_WORLD, refusal, null);

			Plan plan = Plan.make(server, mods);
			gate = new Gate(plan);
			this.plan = plan;
			writeReport("mixins.txt", plan.inventory().text());
			plan.required().problems.forEach(Governance::reportMissing);
		} catch (IOException | RuntimeException | LinkageError e) {
			Log.error(LOG, "weft-fabric could not start. It changes nothing this time and applies no rules", e);
		}

		planNanos = System.nanoTime() - start;
	}

	@Override
	public boolean acceptMixinConfig(ModContainerImpl mod, String config) {
		return plan == null ? super.acceptMixinConfig(mod, config) : !plan.rules().configs().contains(config);
	}

	@Override
	public void afterMixinConfigs(FabricLoaderImpl loader) {
		if (plan == null) return;

		for (Config config : Mixins.getConfigs()) {
			if (config.getName().equals(RUNTIME_MIXINS)) gate.setConfig(config.getConfig());
		}

		gate.checkLoaded(FabricLauncherBase.getLauncher()::isClassLoaded);
	}

	@Override
	public ClassNode classNodeForMixin(String name, ClassNode node) {
		if (plan != null) plan.changeMixin(node);
		return node;
	}

	@Override
	public byte[] applyMixins(IMixinTransformer transformer, String name, byte[] beforeMixins) {
		if (plan == null) return super.applyMixins(transformer, name, beforeMixins);
		if (gate.isNeededFor(transformer, name)) runGate();

		byte[] ready = gate.get(name);
		byte[] ret = ready != null ? ready : transformer.transformClassBytes(name, name, beforeMixins);
		if (ret != null) plan.required().check(name, ret).forEach(Governance::reportMissing);
		return ret;
	}

	private static void reportMissing(String problem) {
		Log.error(LOG, "weft-fabric: a handler that this server needs is missing, so something like an intended dupe will not work: " + problem);
	}

	@Override
	public void beforeGame(ClassLoader gameClassLoader) {
		if (plan == null) {
			Features.decide(Map.of());
		} else {
			runGate();
			report();
		}

		missingClasses = MissingClasses.create(gameClassLoader);
	}

	@Override
	public String checkWorldForAreas() {
		try {
			return world.checkForAreas(server);
		} catch (IOException e) {
			return "weft-fabric could not find out whether areas may run side by side in this world: " + e;
		}
	}

	@Override
	public boolean isKnownMissing(String name) {
		MissingClasses missing = missingClasses;
		return missing != null && missing.isKnown(name);
	}

	@Override
	public void classMissing(String name) {
		MissingClasses missing = missingClasses;
		if (missing != null) missing.add(name);
	}

	@Override
	public void classPathChanged() {
		MissingClasses missing = missingClasses;
		if (missing != null) missing.clear();
	}

	/** Runs before the first class that a feature changes is loaded, at the latest when the game starts. */
	private void runGate() {
		FabricLauncher launcher = FabricLauncherBase.getLauncher();
		MixinEnvironment environment = MixinEnvironment.getCurrentEnvironment();
		IMixinTransformer transformer = (IMixinTransformer) environment.getActiveTransformer();
		// Mixin reads all configs now if it did not do so before, and the inventory gets the mixins that plugins add
		transformer.couldTransformClass(environment, "");

		List<Gate.Invalid> refused = gate.decide(transformer, name -> launcher.getClassByteArray(name, false), name -> launcher.getClassByteArray(name, true), Features::decide);
		if (!refused.isEmpty() && quarantine(refused)) stop(INVALID_CODE, "weft-fabric stops the server, because the JVM refuses some of its changes, see above. They are now in quarantine.txt and stay off. The game was not started yet, so nothing is damaged: start the server again.", null);
	}

	/** Returns false if the next start would not know about it. Then it is better to go on now, without these features. */
	private boolean quarantine(List<Gate.Invalid> refused) {
		ListFile file = Plan.quarantine(server);
		boolean ret = true;

		for (Gate.Invalid invalid : refused) {
			List<String> names = invalid.features().stream().map(feature -> feature.feature.name()).toList();
			Log.error(LOG, "weft-fabric: the JVM refuses " + invalid.className() + " with the changes of " + String.join(", ", names), invalid.error());

			try {
				for (String name : names) file.add(name, "the JVM refused " + invalid.className());
			} catch (IOException e) {
				Log.error(LOG, "weft-fabric could not write " + file.path() + " and goes on without " + String.join(", ", names), e);
				ret = false;
			}
		}

		return ret;
	}

	private void report() {
		Report report = new Report(plan);
		String summary = report.summary((planNanos + gate.nanos()) / 1_000_000);

		if (report.hasProblems()) {
			Log.warn(LOG, summary);
		} else {
			Log.info(LOG, summary);
		}

		writeReport("features.txt", report.details());
		if (plan.inventory().isChanged()) writeReport("mixins.txt", plan.inventory().text());
	}

	/** Nothing depends on a report, so the server starts without it if the disk is full. */
	private void writeReport(String name, String text) {
		try {
			Files.writeString(Files.createDirectories(server.resolve("weft-fabric")).resolve(name), text);
		} catch (IOException e) {
			Log.warn(LOG, "weft-fabric could not write " + name, e);
		}
	}

	private static void stop(int code, String message, Throwable cause) {
		Log.error(LOG, message, cause);
		System.exit(code);
	}
}
