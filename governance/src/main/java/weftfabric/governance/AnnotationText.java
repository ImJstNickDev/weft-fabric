/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.governance;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.MethodNode;

/** Prints annotations as in source code, but with the names that exist at run time. */
final class AnnotationText {
	/** Elements that name something in the target. Others, like string constants, only look alike. */
	private static final Set<String> NAMES = Set.of("method", "field", "target", "targets");

	private AnnotationText() { }

	/** Everything that is written above the method. Libraries like MixinExtras also read the annotations after the {@code first} one. */
	static String ofMethod(AnnotationNode first, MethodNode method, Map<String, String> refmap) {
		return Stream.of(List.of(first), orEmpty(method.visibleAnnotations), orEmpty(method.invisibleAnnotations))
				.flatMap(List::stream)
				.distinct()
				.map(annotation -> of(annotation, refmap))
				.collect(Collectors.joining(" "));
	}

	/** They say which local variable a parameter stands for, for example. */
	static String ofParameters(MethodNode method, Map<String, String> refmap) {
		StringBuilder ret = new StringBuilder();

		for (int i = 0; i < Type.getArgumentCount(method.desc); i++) {
			for (var annotations : Arrays.asList(method.visibleParameterAnnotations, method.invisibleParameterAnnotations)) {
				if (annotations == null || i >= annotations.length) continue;
				for (AnnotationNode annotation : orEmpty(annotations[i])) ret.append(' ').append(i).append(of(annotation, refmap));
			}
		}

		return ret.toString();
	}

	private static List<AnnotationNode> orEmpty(List<AnnotationNode> annotations) {
		return annotations == null ? List.of() : annotations;
	}

	static String of(AnnotationNode annotation, Map<String, String> refmap) {
		String simpleName = simpleName(annotation);
		StringBuilder ret = new StringBuilder("@").append(simpleName);
		List<Object> values = annotation.values;
		if (values == null || values.isEmpty()) return ret.toString();

		boolean onlyValue = values.size() == 2 && values.get(0).equals("value");
		boolean generated = simpleName.equals("Accessor") || simpleName.equals("Invoker");
		ret.append('(');

		for (int i = 0; i < values.size(); i += 2) {
			String key = (String) values.get(i);
			if (i > 0) ret.append(", ");
			if (!onlyValue) ret.append(key).append(" = ");
			ret.append(value(values.get(i + 1), refmap, generated || NAMES.contains(key)));
		}

		return ret.append(')').toString();
	}

	static String simpleName(AnnotationNode annotation) {
		return annotation.desc.substring(annotation.desc.lastIndexOf('/') + 1, annotation.desc.length() - 1);
	}

	private static String value(Object value, Map<String, String> refmap, boolean isName) {
		if (value instanceof String text) return '"' + (isName ? resolve(text, refmap) : text) + '"';
		if (value instanceof AnnotationNode annotation) return of(annotation, refmap);
		if (value instanceof String[] constant) return constant[1];
		if (value instanceof Type type) return type.getClassName() + ".class";

		if (value instanceof List<?> list) {
			String ret = list.stream().map(element -> value(element, refmap, isName)).collect(Collectors.joining(", "));
			return list.size() == 1 ? ret : '{' + ret + '}';
		}

		return String.valueOf(value);
	}

	/** Mixin looks names up without white space and keeps those it does not find. */
	static String resolve(String name, Map<String, String> refmap) {
		return refmap.getOrDefault(name.replaceAll("\\s", ""), name);
	}
}
