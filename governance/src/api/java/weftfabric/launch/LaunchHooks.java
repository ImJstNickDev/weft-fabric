/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.launch;

import java.lang.reflect.InvocationTargetException;

import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.transformer.IMixinTransformer;
import org.spongepowered.asm.service.IMixinAuditTrail;

import net.fabricmc.loader.impl.FabricLoaderImpl;
import net.fabricmc.loader.impl.ModContainerImpl;
import net.fabricmc.loader.impl.util.log.Log;
import net.fabricmc.loader.impl.util.log.LogCategory;

/**
 * Every place where Fabric Loader calls weft-fabric. The methods here change nothing: with
 * {@code -Dweftfabric.mode=off} the loader behaves exactly like upstream.
 *
 * <p>This is Java 8 like the rest of the loader. The real implementation needs Java 21 and is only looked up by name.
 */
public class LaunchHooks {
	public static final String MODE_PROPERTY = "weftfabric.mode";
	/** The mixin config of the runtime mod. */
	public static final String RUNTIME_MIXINS = "weft-fabric.mixins.json";
	private static final String IMPLEMENTATION = "weftfabric.governance.Governance";
	private static final LaunchHooks INSTANCE = create();

	protected LaunchHooks() { }

	public static LaunchHooks get() {
		return INSTANCE;
	}

	private static LaunchHooks create() {
		if ("off".equals(System.getProperty(MODE_PROPERTY))) return new LaunchHooks();

		try {
			return (LaunchHooks) Class.forName(IMPLEMENTATION).getDeclaredConstructor().newInstance();
		} catch (InvocationTargetException e) {
			throw new IllegalStateException("weft-fabric could not start", e.getCause());
		} catch (ReflectiveOperationException | UnsupportedClassVersionError e) {
			Log.warn(LogCategory.GENERAL, "weft-fabric is inactive, this is plain Fabric Loader", e);
			return new LaunchHooks();
		}
	}

	/** All mods are known, none of their mixin configs is registered yet. */
	public void beforeMixinConfigs(FabricLoaderImpl loader) { }

	/** Returns false to leave out one mixin config of one mod. While we are off, the only one left out is our own. */
	public boolean acceptMixinConfig(ModContainerImpl mod, String config) {
		return !config.equals(RUNTIME_MIXINS);
	}

	/** All mixin configs are registered, no class of the game is loaded yet. */
	public void afterMixinConfigs(FabricLoaderImpl loader) { }

	/** Mixin asked for a class, either a mixin or a target. The returned node may be a changed one. */
	public ClassNode classNodeForMixin(String name, ClassNode node) {
		return node;
	}

	/** Receives which mixin was applied where. Null means that nobody listens, as in upstream. */
	public IMixinAuditTrail auditTrail() {
		return null;
	}

	/** Applies all mixins to one class. The result is what gets defined, so nothing can run after this. */
	public byte[] applyMixins(IMixinTransformer transformer, String name, byte[] beforeMixins) {
		return transformer.transformClassBytes(name, name, beforeMixins);
	}

	/** True if looking for a class that is not defined yet would only end in a ClassNotFoundException. */
	public boolean isKnownMissing(String name) {
		return false;
	}

	/** Nobody could find this class. */
	public void classMissing(String name) { }

	/** Classes that were missing may be there now. */
	public void classPathChanged() { }

	/** Areas of a level are about to run side by side. Returns what the owner has to do before they may do that in his world, or null. */
	public String checkWorldForAreas() {
		return null;
	}

	/** The pre-launch entrypoints are done and the game is about to start. */
	public void beforeGame(ClassLoader gameClassLoader) { }
}
