/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.badmods;

import java.lang.reflect.Field;
import java.util.Collection;

import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.MixinEnvironment;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;
import org.spongepowered.asm.mixin.transformer.IMixinTransformer;
import org.spongepowered.asm.mixin.transformer.ext.Extensions;
import org.spongepowered.asm.mixin.transformer.ext.IExtension;
import org.spongepowered.asm.mixin.transformer.ext.ITargetClassContext;

/** Removes a mixin of another mod in the moment when Mixin applies it, like the library MixinSquared. */
public final class CancellingPlugin extends NoPlugin implements IExtension {
	@Override
	public void onLoad(String mixinPackage) {
		IMixinTransformer transformer = (IMixinTransformer) MixinEnvironment.getCurrentEnvironment().getActiveTransformer();
		((Extensions) transformer.getExtensions()).add(this);
	}

	@Override
	public boolean checkActive(MixinEnvironment environment) {
		return true;
	}

	@Override
	public void preApply(ITargetClassContext context) {
		try {
			Field field = context.getClass().getDeclaredField("mixins");
			field.setAccessible(true);
			((Collection<?>) field.get(context)).removeIf(mixin -> ((IMixinInfo) mixin).getClassName().endsWith(".CancelledMixin"));
		} catch (ReflectiveOperationException e) {
			throw new IllegalStateException(e);
		}
	}

	@Override
	public void postApply(ITargetClassContext context) { }

	@Override
	public void export(MixinEnvironment environment, String name, boolean force, ClassNode node) { }
}
