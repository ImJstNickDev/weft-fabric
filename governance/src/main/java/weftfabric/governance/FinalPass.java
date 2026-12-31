/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.governance;

import java.util.List;
import java.util.Set;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.transformer.IMixinTransformer;
import org.spongepowered.asm.transformers.MixinClassWriter;

/**
 * Sees a class after all mixins and may change it, so nothing that another mod does can undo the change.
 *
 * <p>It runs while the class is being loaded and must not load other classes.
 */
interface FinalPass {
	/** All passes, in the order in which they run. */
	List<FinalPass> ALL = List.of();

	/** The classes it wants to see, names written with dots. */
	Set<String> targets();

	/** Returns true if it changed the class. The frames are computed again afterwards. */
	boolean apply(ClassNode node);

	/** Applies all mixins and then all passes to a class. */
	static byte[] applyAll(IMixinTransformer transformer, String name, byte[] beforeMixins) {
		return run(ALL, transformer, name, transformer.transformClassBytes(name, name, beforeMixins));
	}

	/** Mixin's data about classes may only be used under the {@code lock} of its transformer. */
	static byte[] run(List<FinalPass> passes, Object lock, String name, byte[] bytes) {
		List<FinalPass> wanted = passes.stream().filter(pass -> pass.targets().contains(name)).toList();
		if (bytes == null || wanted.isEmpty()) return bytes;

		ClassNode node = new ClassNode();
		new ClassReader(bytes).accept(node, ClassReader.SKIP_FRAMES);
		boolean changed = false;
		for (FinalPass pass : wanted) changed |= pass.apply(node);
		if (!changed) return bytes;

		synchronized (lock) {
			// this one asks Mixin for the superclasses it needs instead of loading them
			ClassWriter writer = new MixinClassWriter(ClassWriter.COMPUTE_FRAMES);
			node.accept(writer);
			return writer.toByteArray();
		}
	}
}
