/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.sharedstate;

import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;

/** A method and what its code does. */
final class MethodInfo {
	final ClassInfo owner;
	final String name;
	final String descriptor;
	final int access;
	/** Null if the method has no code. */
	final Body body;

	MethodInfo(ClassInfo owner, String name, String descriptor, int access, Body body) {
		this.owner = owner;
		this.name = name;
		this.descriptor = descriptor;
		this.access = access;
		this.body = body;
	}

	boolean isStatic() {
		return (access & Opcodes.ACC_STATIC) != 0;
	}

	boolean isAbstract() {
		return (access & Opcodes.ACC_ABSTRACT) != 0;
	}

	boolean isPublic() {
		return (access & Opcodes.ACC_PUBLIC) != 0;
	}

	/** Whether no other class can have another version of this method. */
	boolean isFixed() {
		return (access & (Opcodes.ACC_STATIC | Opcodes.ACC_PRIVATE | Opcodes.ACC_FINAL)) != 0 || (owner.access & Opcodes.ACC_FINAL) != 0 || name.equals("<init>");
	}

	/** Type of a parameter; the object itself has number 0 if the method is not static. */
	Type parameter(int number) {
		return isStatic() ? Type.getArgumentTypes(descriptor)[number] : number == 0 ? Type.getObjectType(owner.name) : Type.getArgumentTypes(descriptor)[number - 1];
	}

	/** Whether code that only knows the class of a library above this one can call the method. */
	boolean isOpen() {
		return (access & (Opcodes.ACC_STATIC | Opcodes.ACC_PRIVATE | Opcodes.ACC_ABSTRACT)) == 0 && !name.startsWith("<");
	}

	String key() {
		return name + descriptor;
	}

	/** By name, so that every run goes through the methods in the same order and finds the same paths. */
	@Override
	public int hashCode() {
		return (31 * owner.hashCode() + name.hashCode()) * 31 + descriptor.hashCode();
	}

	@Override
	public boolean equals(Object other) {
		return this == other;
	}

	@Override
	public String toString() {
		return owner.name + "." + name + descriptor;
	}
}
