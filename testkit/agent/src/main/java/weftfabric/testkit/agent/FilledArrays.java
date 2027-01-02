/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.agent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.analysis.Analyzer;
import org.objectweb.asm.tree.analysis.AnalyzerException;
import org.objectweb.asm.tree.analysis.Frame;
import org.objectweb.asm.tree.analysis.SourceInterpreter;
import org.objectweb.asm.tree.analysis.SourceValue;

/** Finds the instructions that put something into an array, and the fields from which the array was read. The array itself does not know them. */
final class FilledArrays extends SourceInterpreter {
	private FilledArrays() {
		super(Opcodes.ASM9);
	}

	/** Each instruction that fills an array, with those that have read this array from a field. */
	static Map<AbstractInsnNode, List<FieldInsnNode>> find(String owner, MethodNode method) throws AnalyzerException {
		if (!isNeeded(method)) return Map.of();

		Map<AbstractInsnNode, List<FieldInsnNode>> ret = new HashMap<>();
		Frame<SourceValue>[] frames = new Analyzer<>(new FilledArrays()).analyze(owner, method);

		for (int i = 0; i < frames.length; i++) {
			int depth = depthOfFilled(method.instructions.get(i));
			if (depth == 0 || frames[i] == null) continue;

			List<FieldInsnNode> reads = new ArrayList<>();

			for (AbstractInsnNode source : frames[i].getStack(frames[i].getStackSize() - depth).insns) {
				if (source instanceof FieldInsnNode read) reads.add(read);
			}

			if (!reads.isEmpty()) ret.put(method.instructions.get(i), reads);
		}

		return ret;
	}

	private static boolean isNeeded(MethodNode method) {
		boolean reads = false, fills = false;

		for (AbstractInsnNode instruction : method.instructions) {
			reads |= instruction instanceof FieldInsnNode field && field.desc.startsWith("[");
			fills |= depthOfFilled(instruction) > 0;
		}

		return reads && fills;
	}

	/** How deep in the stack the array is that this instruction changes, 0 if there is none. */
	private static int depthOfFilled(AbstractInsnNode instruction) {
		if (instruction.getOpcode() >= Opcodes.IASTORE && instruction.getOpcode() <= Opcodes.SASTORE) return 3;
		if (!(instruction instanceof MethodInsnNode call)) return 0;
		if (call.owner.equals("java/lang/System") && call.name.equals("arraycopy")) return 3;

		boolean isArrays = call.owner.equals("java/util/Arrays") && (call.name.equals("fill") || call.name.equals("sort") || call.name.equals("setAll"));
		return isArrays ? Type.getArgumentTypes(call.desc).length : 0;
	}

	/** A copy of a value comes from where the value came from. */
	@Override
	public SourceValue copyOperation(AbstractInsnNode instruction, SourceValue value) {
		return value;
	}

	@Override
	public SourceValue unaryOperation(AbstractInsnNode instruction, SourceValue value) {
		return instruction.getOpcode() == Opcodes.CHECKCAST ? value : super.unaryOperation(instruction, value);
	}

	/** An array inside of an array belongs to the same field. */
	@Override
	public SourceValue binaryOperation(AbstractInsnNode instruction, SourceValue first, SourceValue second) {
		return instruction.getOpcode() == Opcodes.AALOAD ? first : super.binaryOperation(instruction, first, second);
	}
}
