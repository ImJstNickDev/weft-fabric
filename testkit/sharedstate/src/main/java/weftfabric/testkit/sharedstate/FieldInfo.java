/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.sharedstate;

import org.objectweb.asm.Opcodes;

/** A field, with the class that declares it. {@code signature} has the type arguments, if there are any. */
record FieldInfo(ClassInfo owner, String name, String descriptor, String signature, int access) {
	boolean isStatic() {
		return (access & Opcodes.ACC_STATIC) != 0;
	}

	/** One object per field: two fields are the same only if they are the same object. */
	@Override
	public boolean equals(Object other) {
		return this == other;
	}

	@Override
	public int hashCode() {
		return 31 * owner.hashCode() + name.hashCode();
	}

	@Override
	public String toString() {
		return owner.name + "#" + name;
	}
}
