/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.sharedstate;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.Map;
import java.util.TreeSet;
import java.util.stream.Collectors;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Handle;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.IincInsnNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.IntInsnNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.LookupSwitchInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.MultiANewArrayInsnNode;
import org.objectweb.asm.tree.TableSwitchInsnNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

/** A short number for some code. It changes when the code does, but not when the same mods are only started once more. */
final class Fingerprint {
	private static final int LENGTH = 16;

	private final Map<MethodInfo, String> known = new HashMap<>();

	/** The number for these methods together with some lines of text. */
	String of(Collection<MethodInfo> methods, Collection<String> lines) {
		TreeSet<String> parts = new TreeSet<>(lines);
		for (MethodInfo method : methods) parts.add(of(method));
		return hash(String.join("\n", parts));
	}

	private String of(MethodInfo method) {
		if (!known.containsKey(method)) read(method.owner);
		return known.get(method);
	}

	private void read(ClassInfo info) {
		ClassNode node = new ClassNode();
		new ClassReader(info.code).accept(node, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);

		for (MethodNode method : node.methods) {
			String name = info.name + "." + Names.withoutRandom(method.name) + method.desc;
			known.put(info.methods.get(method.name + method.desc), name + " " + hash(text(method)));
		}
	}

	private static String hash(String text) {
		try {
			byte[] hash = MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8));
			return HexFormat.of().formatHex(hash).substring(0, LENGTH);
		} catch (NoSuchAlgorithmException impossible) {
			throw new IllegalStateException(impossible);
		}
	}

	private static String text(MethodNode method) {
		StringBuilder text = new StringBuilder();
		InsnList code = method.instructions;

		for (AbstractInsnNode instruction : code) {
			if (instruction.getOpcode() >= 0) text.append(instruction.getOpcode()).append(' ').append(text(instruction, code)).append('\n');
		}

		method.tryCatchBlocks.forEach(block -> text.append(place(block.start, code)).append(' ').append(place(block.end, code)).append(' ')
				.append(place(block.handler, code)).append(' ').append(block.type).append('\n'));
		return text.toString();
	}

	private static String text(AbstractInsnNode instruction, InsnList code) {
		return switch (instruction) {
		case MethodInsnNode call -> Names.withoutRandom(call.owner) + "." + Names.withoutRandom(call.name) + call.desc;
		case FieldInsnNode field -> field.owner + "." + Names.withoutRandom(field.name) + field.desc;
		case InvokeDynamicInsnNode call -> Names.withoutRandom(call.name) + call.desc + text(call.bsm) + Arrays.stream(call.bsmArgs)
				.map(argument -> argument instanceof Handle handle ? text(handle) : argument.toString()).collect(Collectors.joining(" "));
		case LdcInsnNode constant -> constant.cst.getClass().getSimpleName() + constant.cst;
		case IntInsnNode number -> String.valueOf(number.operand);
		case VarInsnNode variable -> String.valueOf(variable.var);
		case IincInsnNode add -> add.var + " " + add.incr;
		case TypeInsnNode type -> Names.withoutRandom(type.desc);
		case MultiANewArrayInsnNode array -> array.desc + array.dims;
		case JumpInsnNode jump -> place(jump.label, code);
		case TableSwitchInsnNode table -> table.min + " " + table.max + places(table.labels, code) + place(table.dflt, code);
		case LookupSwitchInsnNode table -> table.keys + places(table.labels, code) + place(table.dflt, code);
		default -> "";
		};
	}

	private static String text(Handle handle) {
		return handle.getTag() + handle.getOwner() + "." + Names.withoutRandom(handle.getName()) + handle.getDesc();
	}

	private static String places(Collection<LabelNode> labels, InsnList code) {
		return labels.stream().map(label -> place(label, code)).collect(Collectors.joining(" ", "[", "]"));
	}

	private static String place(LabelNode label, InsnList code) {
		return String.valueOf(code.indexOf(label));
	}
}
