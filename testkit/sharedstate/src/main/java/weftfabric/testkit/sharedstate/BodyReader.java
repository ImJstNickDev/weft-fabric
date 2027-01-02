/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.sharedstate;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.objectweb.asm.Handle;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.analysis.Analyzer;
import org.objectweb.asm.tree.analysis.AnalyzerException;
import org.objectweb.asm.tree.analysis.Frame;
import org.objectweb.asm.tree.analysis.Interpreter;
import weftfabric.testkit.sharedstate.Origin.Sources;

/** Follows the values through one method and writes down what it does with them. */
final class BodyReader extends Interpreter<Sources> {
	private static final String LAMBDAS = "java/lang/invoke/LambdaMetafactory";

	private final InsnList code;
	private final Map<Integer, Integer> parameterAt = new HashMap<>();
	private final Body body = new Body();
	/** Where an object that this method made becomes known to other code, by the place where it was made. */
	private final Map<Integer, List<Integer>> shown = new HashMap<>();

	private BodyReader(MethodNode method) {
		super(Opcodes.ASM9);
		this.code = method.instructions;
		int place = 0;
		int number = 0;
		if ((method.access & Opcodes.ACC_STATIC) == 0) parameterAt.put(place++, number++);

		for (Type type : Type.getArgumentTypes(method.desc)) {
			parameterAt.put(place, number++);
			place += type.getSize();
		}
	}

	/** Returns null for a method without code. */
	static Body read(String owner, MethodNode method) throws AnalyzerException {
		if (method.instructions.size() == 0) return null;

		BodyReader reader = new BodyReader(method);
		reader.collect(new Analyzer<>(reader).analyze(owner, method));
		return reader.body;
	}

	private void collect(Frame<Sources>[] frames) {
		for (AbstractInsnNode instruction : code) {
			Frame<Sources> frame = frames[code.indexOf(instruction)];
			if (frame != null) collect(instruction, code.indexOf(instruction), frame);
		}

		body.writes.replaceAll(write -> new Body.Write(write.at(), write.owner(), write.name(), write.descriptor(), write.object(), write.value(), isFresh(write)));
	}

	private void collect(AbstractInsnNode instruction, int at, Frame<Sources> frame) {
		int opcode = instruction.getOpcode();
		int top = frame.getStackSize() - 1;

		if (instruction instanceof MethodInsnNode call) {
			Sources[] arguments = arguments(frame, Type.getArgumentCount(call.desc) + (opcode == Opcodes.INVOKESTATIC ? 0 : 1));
			body.calls.put(at, new Body.Call(at, opcode, call.owner, call.name, call.desc, arguments));
			boolean constructor = call.name.equals("<init>");

			for (int i = constructor ? 1 : 0; i < arguments.length; i++) {
				show(arguments[i], at);
				if (i > 0 && !Libraries.holdsNumbers(call.owner) && !Libraries.neverChanges(call.owner)) putInto(arguments[0], arguments[i]);
			}
		} else if (instruction instanceof InvokeDynamicInsnNode call && target(call) != null) {
			Sources[] kept = arguments(frame, Type.getArgumentCount(call.desc));
			String method = call.name + "/" + Type.getArgumentCount(((Type) call.bsmArgs[0]).getDescriptor());
			body.lambdas.put(at, new Body.Lambda(at, Type.getReturnType(call.desc).getInternalName(), method, target(call), kept,
					Type.getArgumentTypes(call.desc), ((Type) call.bsmArgs[2]).getArgumentTypes()));
			for (Sources value : kept) show(value, at);
		} else if (instruction instanceof FieldInsnNode field) {
			body.fields.add(field.owner + "." + field.name);

			if (opcode == Opcodes.PUTSTATIC || opcode == Opcodes.PUTFIELD) {
				Sources object = opcode == Opcodes.PUTSTATIC ? null : frame.getStack(top - 1);
				body.writes.add(new Body.Write(at, field.owner, field.name, field.desc, object, frame.getStack(top), false));
				show(frame.getStack(top), at);
			}
		} else if (opcode == Opcodes.NEW) {
			body.made.put(at, ((TypeInsnNode) instruction).desc);
		} else if (opcode >= Opcodes.IASTORE && opcode <= Opcodes.SASTORE) {
			body.stores.add(new Body.Store(at, frame.getStack(top - 2), frame.getStack(top)));
			show(frame.getStack(top), at);
			putInto(whole(frame.getStack(top - 2)), frame.getStack(top));
		} else if (opcode == Opcodes.ARETURN) {
			body.returned = body.returned.with(frame.getStack(top));
		} else if (opcode == Opcodes.MONITORENTER && body.lockedFrom < 0) {
			body.lockedFrom = at;
		} else if (opcode == Opcodes.MONITOREXIT) {
			body.lockedTo = at;
		}
	}

	private static Sources[] arguments(Frame<Sources> frame, int count) {
		Sources[] arguments = new Sources[count];

		for (int i = 0; i < count; i++) {
			arguments[i] = frame.getStack(frame.getStackSize() - count + i);
		}

		return arguments;
	}

	private void show(Sources value, int at) {
		for (Origin origin : value.from) {
			if (origin instanceof Origin.Made made) shown.computeIfAbsent(made.at(), key -> new ArrayList<>(2)).add(at);
		}
	}

	/** An array can be a part of a bigger one that was made here. */
	private static Sources whole(Sources array) {
		Origin[] from = array.from.clone();

		for (int i = 0; i < from.length; i++) {
			if (from[i] instanceof Origin.Inside inside) from[i] = new Origin.Made(inside.at());
		}

		return new Sources(1, from);
	}

	private void putInto(Sources container, Sources value) {
		if (value.from.length == 0) return;

		for (Origin origin : container.from) {
			if (origin instanceof Origin.Made made) body.contents.merge(made.at(), value, Sources::with);
		}
	}

	/** Whether the object was made here and nobody else can have it when the field is written, also not from an earlier round of a loop. */
	private boolean isFresh(Body.Write write) {
		if (write.object() == null || write.object().from.length == 0) return false;

		for (Origin origin : write.object().from) {
			if (!(origin instanceof Origin.Made made)) return false;

			for (int shownAt : shown.getOrDefault(made.at(), List.of())) {
				if (shownAt < write.at() || isRepeated(made.at(), write.at(), shownAt)) return false;
			}
		}

		return true;
	}

	private boolean isRepeated(int made, int write, int shownAt) {
		for (AbstractInsnNode instruction : code) {
			if (instruction instanceof JumpInsnNode jump) {
				int from = code.indexOf(jump);
				int to = code.indexOf(jump.label);
				if (made < to && to <= write && write <= from && shownAt <= from) return true;
			}
		}

		return false;
	}

	/** The code behind a lambda, or null for other dynamic calls: text with values in it, records, switches. */
	private static Handle target(InvokeDynamicInsnNode call) {
		return call.bsm.getOwner().equals(LAMBDAS) ? (Handle) call.bsmArgs[1] : null;
	}

	private static Sources plain(Type type) {
		return type.getSize() == 2 ? Sources.WIDE : Sources.PLAIN;
	}

	/** Whether something can be kept in a value of this type. */
	private static boolean isObject(Type type) {
		return type.getSort() == Type.ARRAY || type.getSort() == Type.OBJECT && !Libraries.isValue(type.getInternalName());
	}

	@Override
	public Sources newValue(Type type) {
		return type == Type.VOID_TYPE ? null : type == null ? Sources.PLAIN : plain(type);
	}

	@Override
	public Sources newParameterValue(boolean isInstance, int local, Type type) {
		return isObject(type) ? new Sources(1, new Origin.Parameter(parameterAt.get(local))) : plain(type);
	}

	@Override
	public Sources newOperation(AbstractInsnNode instruction) {
		return switch (instruction.getOpcode()) {
		case Opcodes.NEW -> new Sources(1, new Origin.Made(code.indexOf(instruction)));
		case Opcodes.GETSTATIC -> field((FieldInsnNode) instruction);
		case Opcodes.LCONST_0, Opcodes.LCONST_1, Opcodes.DCONST_0, Opcodes.DCONST_1 -> Sources.WIDE;
		case Opcodes.LDC -> ((LdcInsnNode) instruction).cst instanceof Long || ((LdcInsnNode) instruction).cst instanceof Double ? Sources.WIDE : Sources.PLAIN;
		default -> Sources.PLAIN;
		};
	}

	private static Sources field(FieldInsnNode field) {
		Type type = Type.getType(field.desc);
		return isObject(type) ? new Sources(1, new Origin.Kept(field.owner, field.name)) : plain(type);
	}

	@Override
	public Sources copyOperation(AbstractInsnNode instruction, Sources value) {
		return value;
	}

	@Override
	public Sources unaryOperation(AbstractInsnNode instruction, Sources value) {
		return switch (instruction.getOpcode()) {
		case Opcodes.CHECKCAST -> value;
		case Opcodes.GETFIELD -> field((FieldInsnNode) instruction);
		case Opcodes.NEWARRAY, Opcodes.ANEWARRAY -> new Sources(1, new Origin.Made(code.indexOf(instruction)));
		case Opcodes.LNEG, Opcodes.DNEG, Opcodes.I2L, Opcodes.I2D, Opcodes.L2D, Opcodes.F2L, Opcodes.F2D, Opcodes.D2L -> Sources.WIDE;
		default -> Sources.PLAIN;
		};
	}

	@Override
	public Sources binaryOperation(AbstractInsnNode instruction, Sources first, Sources second) {
		return switch (instruction.getOpcode()) {
		case Opcodes.AALOAD -> inside(first);
		case Opcodes.LALOAD, Opcodes.DALOAD, Opcodes.LADD, Opcodes.DADD, Opcodes.LSUB, Opcodes.DSUB, Opcodes.LMUL, Opcodes.DMUL, Opcodes.LDIV,
				Opcodes.DDIV, Opcodes.LREM, Opcodes.DREM, Opcodes.LSHL, Opcodes.LSHR, Opcodes.LUSHR, Opcodes.LAND, Opcodes.LOR, Opcodes.LXOR -> Sources.WIDE;
		default -> Sources.PLAIN;
		};
	}

	/** What can come out of a container: of one that was made here, only what was put into it. */
	private static Sources inside(Sources container) {
		Origin[] from = container.from.clone();

		for (int i = 0; i < from.length; i++) {
			if (from[i] instanceof Origin.Made made) from[i] = new Origin.Inside(made.at());
		}

		return new Sources(1, from);
	}

	@Override
	public Sources ternaryOperation(AbstractInsnNode instruction, Sources first, Sources second, Sources third) {
		return Sources.PLAIN;
	}

	@Override
	public Sources naryOperation(AbstractInsnNode instruction, List<? extends Sources> values) {
		int at = code.indexOf(instruction);

		if (instruction instanceof MethodInsnNode call) {
			Type type = Type.getReturnType(call.desc);
			if (!isObject(type)) return plain(type);

			return Libraries.isLibrary(call.owner) ? libraryAnswer(call, at, values) : new Sources(1, new Origin.Answer(at));
		} else if (instruction instanceof InvokeDynamicInsnNode call) {
			return target(call) == null ? plain(Type.getReturnType(call.desc)) : new Sources(1, new Origin.Function(at));
		}

		return new Sources(1, new Origin.Made(at)); // an array with several dimensions
	}

	/** What a library returns comes from what was given to it, or is new. */
	private Sources libraryAnswer(MethodInsnNode call, int at, List<? extends Sources> values) {
		if (Libraries.returnsItself(call.owner, call.desc)) return values.getFirst();

		boolean numbers = Libraries.holdsNumbers(call.owner);
		Sources given = Sources.PLAIN;

		for (int i = 0; i < values.size(); i++) {
			// a map returns one of its values, or the one that was given for the case that it has none, but never the key
			boolean key = i == 1 && call.getOpcode() != Opcodes.INVOKESTATIC && Libraries.isContainer(call.owner);
			if (!key) given = given.with(numbers ? values.get(i) : inside(values.get(i)));
		}

		if (given.from.length > 0 && !Libraries.copies(call.name)) return given;
		if (given.from.length > 0 && !numbers) body.contents.put(at, given);

		return new Sources(1, new Origin.Made(at));
	}

	@Override
	public void returnOperation(AbstractInsnNode instruction, Sources value, Sources expected) {
	}

	@Override
	public Sources merge(Sources one, Sources other) {
		return one.size == other.size ? one.with(other) : Sources.PLAIN;
	}
}
