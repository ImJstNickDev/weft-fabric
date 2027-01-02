/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.sharedstate;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.objectweb.asm.Handle;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import weftfabric.testkit.sharedstate.Origin.Sources;

/** What the code of one method does. {@code at} is the number of the instruction. */
final class Body {
	/** A call. The first argument is the object itself unless the method is static. */
	record Call(int at, int opcode, String owner, String name, String descriptor, Sources[] arguments) {
		boolean isStatic() {
			return opcode == Opcodes.INVOKESTATIC;
		}

		String key() {
			return name + descriptor;
		}
	}

	/**
	 * A lambda or method reference: the interface it becomes, the method of that with its number of parameters, the code behind it, and what it keeps.
	 * {@code takes} are the types that the code really expects where the interface only says {@code Object}.
	 */
	record Lambda(int at, String type, String method, Handle target, Sources[] kept, Type[] keptTypes, Type[] takes) {
	}

	/** A field gets a new value. {@code object} is null for a static field. {@code fresh}: nobody else can know the object yet. */
	record Write(int at, String owner, String name, String descriptor, Sources object, Sources value, boolean fresh) {
	}

	/** An array gets a new element. */
	record Store(int at, Sources array, Sources value) {
	}

	final Map<Integer, Call> calls = new HashMap<>(4);
	final Map<Integer, Lambda> lambdas = new HashMap<>(0);
	final List<Write> writes = new ArrayList<>(0);
	final List<Store> stores = new ArrayList<>(0);
	/** Classes of which the method makes objects, by instruction. */
	final Map<Integer, String> made = new HashMap<>(2);
	/** What was put into the objects, arrays and copies that this method makes. */
	final Map<Integer, Sources> contents = new HashMap<>(0);
	/** Every field that the method reads or writes, as class and name. */
	final Set<String> fields = new LinkedHashSet<>(4);
	Sources returned = Sources.PLAIN;
	/** First and last instruction of the part that runs with a monitor, or -1. */
	int lockedFrom = -1;
	int lockedTo = -1;
}
