/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.sharedstate;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.objectweb.asm.Opcodes;

/** One class of the recording. Names are internal names with slashes. */
final class ClassInfo {
	final String name;
	final String superName;
	private final List<String> above;
	final int access;
	final byte[] code;
	/** Name and descriptor to method. */
	final Map<String, MethodInfo> methods = new LinkedHashMap<>();
	final Map<String, FieldInfo> fields = new LinkedHashMap<>();

	ClassInfo(String name, String superName, List<String> interfaces, int access, byte[] code) {
		this.name = name;
		this.superName = superName;
		this.above = new ArrayList<>(interfaces);
		if (superName != null) above.addFirst(superName);
		this.access = access;
		this.code = code;
	}

	/** What it extends and implements itself. */
	List<String> above() {
		return above;
	}

	boolean isInterface() {
		return (access & Opcodes.ACC_INTERFACE) != 0;
	}

	boolean isAbstract() {
		return (access & Opcodes.ACC_ABSTRACT) != 0;
	}

	/** By name, so that every run goes through the classes in the same order and finds the same paths. */
	@Override
	public int hashCode() {
		return name.hashCode();
	}

	@Override
	public boolean equals(Object other) {
		return this == other;
	}

	@Override
	public String toString() {
		return name;
	}
}
