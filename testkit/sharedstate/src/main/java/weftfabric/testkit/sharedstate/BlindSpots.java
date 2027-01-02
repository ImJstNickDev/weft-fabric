/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.sharedstate;

import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Pattern;

import org.objectweb.asm.Opcodes;

/**
 * Methods of a walk where reading the code is not enough, because what runs or what changes is only known while the server runs, and methods that ask which
 * thread they run on. Each of them has to be read by somebody.
 */
final class BlindSpots {
	static final String REFLECTION = "reflection";
	static final String NATIVE = "native code";
	static final String THREAD = "asks for the thread";
	static final String FUNCTION = "a function that nobody knows";
	static final String MISSING = "uses a class that is not in the recording";

	private static final Pattern REFLECTING = Pattern.compile("java/lang/reflect/(Method\\.invoke|Constructor\\.newInstance|Field\\.(get|set)\\w*)|java/lang/Class\\.newInstance"
			+ "|java/lang/invoke/(MethodHandle\\.(invoke\\w*|bindTo)|VarHandle\\.\\w+)|(sun|jdk/internal)/misc/Unsafe\\.\\w+"
			+ "|java/util/concurrent/atomic/Atomic\\w+FieldUpdater\\.\\w+|java/util/ServiceLoader\\.\\w+");
	private static final Pattern THREADS = Pattern.compile("java/lang/Thread\\.(currentThread|holdsLock|getId|threadId|getName|isInterrupted|interrupted|getStackTrace)|java/lang/StackWalker\\.\\w+");

	private static final Pattern FUNCTIONS = Pattern.compile("java/util/function/.*|java/lang/Runnable|java/util/concurrent/Callable|java/util/Comparator|kotlin/jvm/functions/.*"
			+ "|com/google/common/base/(Function|Predicate|Supplier)|com/mojang/datafixers/util/Function\\d+|it/unimi/dsi/fastutil/.*(Function|Consumer|Predicate|Operator|Comparator)");

	private final Recording recording;
	private final Map<MethodInfo, Set<String>> found = new TreeMap<>((one, other) -> one.toString().compareTo(other.toString()));

	BlindSpots(Recording recording, Calls calls, Walk walk) {
		this.recording = recording;

		for (MethodInfo method : walk.reached()) {
			if ((method.access & Opcodes.ACC_NATIVE) != 0) add(method, NATIVE);
			if (method.body == null) continue;

			if (method.body.lambdas.values().stream().anyMatch(lambda -> isMissing(lambda.target().getOwner()))) add(method, MISSING);

			for (Body.Write write : method.body.writes) {
				boolean isUnknown = recording.field(write.owner(), write.name()) == null;
				if (isUnknown && (write.object() == null || isMissing(write.owner()))) add(method, MISSING);
			}

			for (Body.Call call : method.body.calls.values()) {
				String name = call.owner() + "." + call.name();

				if (isMissing(call.owner())) {
					add(method, MISSING);
				} else if (REFLECTING.matcher(name).matches()) {
					add(method, REFLECTION);
				} else if (THREADS.matcher(name).matches() || calls.targets(call).stream().anyMatch(BlindSpots::tellsThread)) {
					add(method, THREAD);
				} else if (isFunction(call) && !walk.knowsFunctions(method, call)) {
					add(method, FUNCTION);
				}
			}
		}
	}

	/** The class of a mod that is not there, of the client, or one that was only made while the server ran. */
	private boolean isMissing(String type) {
		return !Libraries.isLibrary(type) && recording.find(type) == null;
	}

	/** Whether the answer of the method is whether it runs on a certain thread. */
	private static boolean tellsThread(MethodInfo method) {
		return method.descriptor.equals("()Z") && method.body != null
				&& method.body.calls.values().stream().anyMatch(call -> THREADS.matcher(call.owner() + "." + call.name()).matches());
	}

	private static boolean isFunction(Body.Call call) {
		return call.opcode() == Opcodes.INVOKEINTERFACE && FUNCTIONS.matcher(call.owner()).matches();
	}

	private void add(MethodInfo method, String kind) {
		found.computeIfAbsent(method, key -> new TreeSet<>()).add(kind);
	}

	Map<MethodInfo, Set<String>> found() {
		return found;
	}
}
