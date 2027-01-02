/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.probe;

import java.util.List;
import java.util.Set;

import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

/**
 * Applies no mixin without a scenario, and those in the trace package only for a scenario with a trace window or with boxes.
 * Those in the package for areas change the engine itself. On stock Fabric it does not exist, and then they do nothing.
 *
 * <p>The config gives all of them a high priority, so they lie around what our runtime does in the same place.
 */
public final class ProbePlugin implements IMixinConfigPlugin {
	/** These do not change what the game does, except where a command of the scenario asks for it. */
	private static final Set<String> IN_A_FREE_RUN = Set.of("ChunkStepMixin", "MinecraftServerMixin", "ServerPlayerMixin", "TracingExecutorMixin");

	@Override
	public boolean shouldApplyMixin(String target, String mixin) {
		Scenario scenario = Scenario.CURRENT;

		if (scenario == null || scenario.audit) {
			return false;
		}

		if (mixin.endsWith(".areas.ItemStackMixin")) {
			return scenario.lateCalls > 0;
		}

		if (scenario.free && !mixin.contains(".areas.")) {
			return IN_A_FREE_RUN.contains(mixin.substring(mixin.lastIndexOf('.') + 1));
		}

		return scenario.trace != null || !scenario.boxes.isEmpty() || !mixin.contains(".trace.");
	}

	@Override
	public void onLoad(String mixinPackage) {
	}

	@Override
	public String getRefMapperConfig() {
		return null;
	}

	@Override
	public void acceptTargets(Set<String> own, Set<String> others) {
	}

	@Override
	public List<String> getMixins() {
		return null;
	}

	@Override
	public void preApply(String target, ClassNode node, String mixin, IMixinInfo info) {
	}

	@Override
	public void postApply(String target, ClassNode node, String mixin, IMixinInfo info) {
	}
}
