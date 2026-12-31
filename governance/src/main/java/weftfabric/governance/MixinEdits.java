/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.governance;

import java.lang.reflect.Field;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.extensibility.IMixinConfig;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;
import org.spongepowered.asm.util.Annotations;

import net.fabricmc.loader.impl.util.log.Log;

/** The ways to keep Mixin from applying something. */
final class MixinEdits {
	private MixinEdits() { }

	/** A mixin without targets is valid and never applied. Only works before Mixin has read the class. */
	static void leaveOut(ClassNode mixin) {
		AnnotationNode annotation = Annotations.getInvisible(mixin, Mixin.class);
		Annotations.setValue(annotation, "value", List.of());
		Annotations.setValue(annotation, "targets", List.of());
	}

	static void setPriority(ClassNode mixin, int priority) {
		Annotations.setValue(Annotations.getInvisible(mixin, Mixin.class), "priority", priority);
	}

	static void leaveOut(ClassNode mixin, String handler) {
		List<MethodNode> left = mixin.methods.stream().filter(method -> method.name.equals(handler)).toList();
		mixin.methods.removeAll(left);

		for (MethodNode method : left) {
			Member self = new Member(mixin.name, method.name, method.desc);
			if (mixin.methods.stream().noneMatch(other -> Bypassed.calls(other).contains(self))) continue;

			// other code of the mixin calls it, so it has to stay as a normal method
			if (method.visibleAnnotations != null) method.visibleAnnotations.removeIf(ModMixin::isInjector);
			method.visibleParameterAnnotations = null;
			method.invisibleParameterAnnotations = null;
			mixin.methods.add(method);
		}
	}

	/**
	 * Takes mixins out of the list that Mixin made when it read the config. Classes that are changed later look as if these
	 * mixins never existed. The caller must hold the lock of the transformer.
	 */
	static void detach(IMixinConfig config, Set<String> mixins) {
		try {
			Field field = config.getClass().getDeclaredField("mixinMapping");
			field.setAccessible(true);
			@SuppressWarnings("unchecked")
			Map<String, List<IMixinInfo>> byTarget = (Map<String, List<IMixinInfo>>) field.get(config);
			byTarget.values().forEach(list -> list.removeIf(mixin -> mixins.contains(mixin.getClassName())));
			byTarget.values().removeIf(List::isEmpty); // with an empty list Mixin would still rewrite the class
		} catch (ReflectiveOperationException e) {
			Log.error(Governance.LOG, "weft-fabric does not know this version of Mixin. Features that are off stay in the classes, but do nothing", e);
		}
	}
}
