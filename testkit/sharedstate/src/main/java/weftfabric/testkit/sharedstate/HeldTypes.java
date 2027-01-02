/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.sharedstate;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.signature.SignatureReader;
import org.objectweb.asm.signature.SignatureVisitor;
import weftfabric.testkit.sharedstate.Calls.Function;

/** Tells of which classes the objects can be that a field holds: by its type, by what is in the angle brackets, and by the values that it gets. */
final class HeldTypes {
	private static final String VARIABLE = "?";
	/** These classes keep an object only if it is the same for everybody, like an empty list. */
	private static final Pattern CODECS = Pattern.compile(".*(Codec|Encoder|Decoder|Serializer|TypeTest)");

	private final Recording recording;
	private final Names names;
	private final Functions functions;
	private final Map<FieldInfo, Set<ClassInfo>> values = new HashMap<>();
	private final Map<String, Boolean> holdsArguments = new HashMap<>();

	HeldTypes(Recording recording, Names names, Functions functions) {
		this.recording = recording;
		this.names = names;
		this.functions = functions;

		for (ClassInfo info : recording.classes()) {
			for (MethodInfo method : info.methods.values()) {
				if (method.body != null) method.body.writes.forEach(write -> addValue(method, write));
			}
		}
	}

	private void addValue(MethodInfo method, Body.Write write) {
		ClassInfo declared = recording.find(Type.getType(write.descriptor()).getInternalName());
		FieldInfo field = declared == null ? null : recording.field(write.owner(), write.name());
		if (field == null) return;

		Set<ClassInfo> possible = values.computeIfAbsent(field, key -> new HashSet<>());

		for (Origin origin : write.value().from) {
			ClassInfo made = origin instanceof Origin.Made here && method.body.made.containsKey(here.at()) ? recording.find(method.body.made.get(here.at())) : null;

			if (made == null) {
				possible.addAll(withAllBelow(narrower(type(method, origin), declared)));
			} else {
				possible.add(made);
			}
		}
	}

	private Type type(MethodInfo method, Origin origin) {
		return switch (origin) {
		case Origin.Answer answer -> Type.getReturnType(method.body.calls.get(answer.at()).descriptor());
		case Origin.Parameter parameter -> method.parameter(parameter.number());
		case Origin.Kept kept -> {
			FieldInfo field = recording.field(kept.owner(), kept.name());
			yield field == null ? null : Type.getType(field.descriptor());
		}
		default -> null;
		};
	}

	private ClassInfo narrower(Type type, ClassInfo declared) {
		ClassInfo info = type == null || type.getSort() != Type.OBJECT ? null : recording.find(type.getInternalName());
		return info != null && recording.allAbove(info.name).contains(declared) ? info : declared;
	}

	private Set<ClassInfo> withAllBelow(ClassInfo info) {
		Set<ClassInfo> all = new HashSet<>(recording.allBelow(info.name));
		all.add(info);
		return all;
	}

	/** Every class that an object in the field, or in a list or map in the field, can have. Also what the functions in it keep. */
	Set<ClassInfo> by(FieldInfo field) {
		Type type = Type.getType(field.descriptor());
		Set<String> declared = declared(field);
		Set<ClassInfo> all = new LinkedHashSet<>();

		if (type.getSort() == Type.OBJECT && values.containsKey(field)) {
			declared.remove(type.getInternalName());
			all.addAll(values.get(field));
		}

		if (type.getSort() == Type.OBJECT && !Libraries.runsLater(type.getInternalName())) {
			for (Function function : functions.in(field)) {
				if (function.lambda == null) {
					declared.add(function.type.name);
					continue;
				}

				for (Type kept : function.lambda.keptTypes()) {
					declared.add(kept.getSort() == Type.ARRAY ? kept.getElementType().getInternalName() : kept.getInternalName());
				}
			}
		}

		for (String name : declared) {
			if (recording.find(name) != null) all.addAll(withAllBelow(recording.find(name)));
		}

		return all;
	}

	/** The functions that are in the field. */
	Set<Function> functions(FieldInfo field) {
		return functions.in(field);
	}

	/** The classes in the declaration of the field. */
	Set<String> declared(FieldInfo field) {
		Set<String> types = new LinkedHashSet<>();
		new SignatureReader(field.signature() == null ? field.descriptor() : field.signature()).acceptType(new Declaration(types));
		return types;
	}

	/** Whether an object of this generic class has something of the type that is given in angle brackets. A codec or a filter for blocks has no block. */
	private boolean holdsArguments(String type) {
		if (Libraries.isLibrary(type)) return Libraries.holdsArguments(type);
		if (CODECS.matcher(names.of(type)).matches()) return false;

		Boolean known = holdsArguments.putIfAbsent(type, false); // false as long as it is not clear, for classes that name themselves
		if (known != null) return known;

		boolean holds = false;
		List<ClassInfo> all = new ArrayList<>(recording.allBelow(type));
		all.addAll(recording.allAbove(type));

		for (ClassInfo info : all) {
			for (FieldInfo field : info.fields.values()) {
				holds |= !field.isStatic() && field.signature() != null && declared(field).contains(VARIABLE);
			}
		}

		holdsArguments.put(type, holds);
		return holds;
	}

	/** Collects the classes in a declaration, without those in angle brackets that only say what something works with. */
	private final class Declaration extends SignatureVisitor {
		private final Set<String> types;
		private String name;

		Declaration(Set<String> types) {
			super(Opcodes.ASM9);
			this.types = types;
		}

		@Override
		public void visitClassType(String type) {
			name = type;
			types.add(type);
		}

		@Override
		public void visitInnerClassType(String type) {
			name += "$" + type;
			types.add(name);
		}

		@Override
		public void visitTypeVariable(String variable) {
			types.add(VARIABLE);
		}

		@Override
		public SignatureVisitor visitTypeArgument(char wildcard) {
			return new Declaration(holdsArguments(name) ? types : new LinkedHashSet<>());
		}
	}
}
