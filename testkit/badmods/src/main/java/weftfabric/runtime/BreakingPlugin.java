/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime;

import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;
import weftfabric.badmods.NoPlugin;

/** Makes InvalidMixin invalid: its handler calls a method of String on a number. */
public final class BreakingPlugin extends NoPlugin {
	@Override
	public void postApply(String target, ClassNode node, String mixin, IMixinInfo info) {
		if (!mixin.endsWith(".InvalidMixin")) return;

		for (MethodNode method : node.methods) {
			if (!method.name.endsWith("$invalid")) continue;

			InsnList broken = new InsnList();
			broken.add(new InsnNode(Opcodes.ICONST_0));
			broken.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, "java/lang/String", "length", "()I"));
			broken.add(new InsnNode(Opcodes.POP));
			method.instructions.insert(broken);
		}
	}
}
