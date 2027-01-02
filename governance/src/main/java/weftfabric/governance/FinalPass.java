/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.governance;

import java.util.function.Predicate;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.tree.ClassNode;

/** Changes a class after all mixins, so nothing that another mod does can undo the change. */
final class FinalPass {
	private FinalPass() { }

	/**
	 * Returns the same array if {@code change} says that it left the class alone.
	 *
	 * @param change must not add jumps or put values of another type into a variable: the JVM gets the frames that were there
	 *     before. To make new ones we would have to know the superclasses of everything the class uses, and some mods use
	 *     classes that are not installed
	 */
	static byte[] run(byte[] bytes, Predicate<ClassNode> change) {
		ClassNode node = new ClassNode();
		new ClassReader(bytes).accept(node, 0);
		if (!change.test(node)) return bytes;

		ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
		node.accept(writer);
		return writer.toByteArray();
	}
}
