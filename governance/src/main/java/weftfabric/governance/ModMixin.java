/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.governance;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.spongepowered.asm.mixin.Implements;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;
import org.spongepowered.asm.mixin.injection.selectors.ElementNode;
import org.spongepowered.asm.mixin.injection.selectors.ITargetSelector;
import org.spongepowered.asm.mixin.injection.selectors.ITargetSelectorByName;
import org.spongepowered.asm.mixin.injection.selectors.TargetSelector;
import org.spongepowered.asm.util.Annotations;
import weftfabric.launch.HandlerSelector;

/**
 * What one mixin class does to its targets. Class names are written with dots, members have the names of the running game.
 *
 * @param interfaces what the targets implement afterwards
 * @param fields what the targets get, name and descriptor
 */
record ModMixin(String mod, String config, String name, String kind, List<String> targets, int priority, List<String> interfaces, List<String> fields,
		List<Change> changes) {
	private static final String OVERWRITE = Type.getDescriptor(Overwrite.class);
	private static final Set<String> GENERATED = Set.of(Type.getDescriptor(Accessor.class), Type.getDescriptor(Invoker.class));

	/**
	 * One method of a mixin.
	 *
	 * @param annotation all of them in source form, null for a method that is only added or replaces one with the same name
	 * @param selectors which methods of the target an injector changes, empty for everything else
	 * @param expect how many places an injector wants to change, 1 if it does not say
	 * @param helpers other methods of the mixin that it uses, name and descriptor in one string
	 */
	record Change(String name, String desc, String annotation, List<Selector> selectors, int expect, List<String> helpers, String hash) {
		boolean isInjector() {
			return !selectors.isEmpty();
		}

		/** Mixin writes the code of these. */
		boolean isAccessor() {
			return annotation != null && (annotation.startsWith("@Accessor") || annotation.startsWith("@Invoker"));
		}

		/** The name of the method that an invoker calls, or null. In the annotation the types can follow it. */
		String invoked() {
			String start = "@Invoker(\"";
			if (annotation == null || !annotation.startsWith(start)) return null;

			String text = annotation.substring(start.length(), annotation.indexOf('"', start.length()));
			return TargetSelector.parse(text, null) instanceof ITargetSelectorByName selector ? selector.getName() : null;
		}

		/** The handler stands around the whole method. */
		boolean wraps() {
			return annotation != null && annotation.startsWith("@WrapMethod(");
		}

		/** The handler can decide that the rest of the method does not run. */
		boolean canCancel() {
			return annotation != null && annotation.startsWith("@Inject(") && annotation.contains("cancellable = true");
		}

		boolean touches(Member method) {
			return isInjector() ? selectors.stream().anyMatch(selector -> selector.matches(method)) : name.equals(method.name()) && desc.equals(method.desc());
		}

		@Override
		public String toString() {
			return (annotation == null ? "adds " : annotation + ' ') + name + desc + " [" + hash + ']';
		}
	}

	/** Without {@code parsed} only Mixin or a library knows what it means, so it may be any method. */
	record Selector(String text, ITargetSelector parsed) {
		static Selector of(String name, Map<String, String> refmap) {
			if (name.startsWith(HandlerSelector.START)) return new Selector(name, HandlerSelector.parse(name.substring(HandlerSelector.START.length(), name.length() - 1), null));

			String resolved = AnnotationText.resolve(name, refmap);
			return new Selector(resolved, name.startsWith("@") ? null : TargetSelector.parse(resolved, null));
		}

		boolean matches(Member method) {
			if (parsed == null) return true;

			return parsed.match(ElementNode.of(new MethodInsnNode(Opcodes.INVOKESTATIC, method.owner(), method.name(), method.desc(), false))).isMatch();
		}
	}

	/** An interface that only gives access to members of the target. */
	boolean isAccessor() {
		return kind.equals("accessor");
	}

	/** Returns null if the class is not a mixin. {@code refmaps} is what {@link MixinConfigFile#readRefmap} returns. */
	static ModMixin read(MixinConfigFile config, Map<String, Map<String, String>> refmaps, ClassNode node) {
		AnnotationNode mixin = Annotations.getInvisible(node, Mixin.class);
		if (mixin == null) return null;

		Map<String, String> refmap = refmaps.getOrDefault(node.name, Map.of());
		List<String> targets = new ArrayList<>();
		for (Type target : Annotations.<Type>getValue(mixin, "value", true)) targets.add(target.getClassName());
		for (String target : Annotations.<String>getValue(mixin, "targets", true)) targets.add(AnnotationText.resolve(target, refmap).replace('/', '.'));

		List<String> interfaces = new ArrayList<>();
		for (String added : node.interfaces) interfaces.add(added.replace('/', '.'));
		AnnotationNode soft = Annotations.getInvisible(node, Implements.class);

		if (soft != null) {
			for (AnnotationNode added : Annotations.<AnnotationNode>getValue(soft, "value", true)) interfaces.add(Annotations.<Type>getValue(added, "iface").getClassName());
		}

		List<String> fields = new ArrayList<>();

		for (FieldNode field : node.fields) {
			if (Annotations.getVisible(field, Shadow.class) == null) fields.add(field.name + ' ' + field.desc);
		}

		List<Change> changes = new ArrayList<>();

		for (MethodNode method : node.methods) {
			if (method.name.equals("<init>") || Annotations.getVisible(method, Shadow.class) != null) continue;
			if ((method.access & (Opcodes.ACC_SYNTHETIC | Opcodes.ACC_PRIVATE)) == (Opcodes.ACC_SYNTHETIC | Opcodes.ACC_PRIVATE)) continue; // a lambda, counted with its user

			changes.add(change(node, method, targets, refmap));
		}

		boolean isInterface = (node.access & Opcodes.ACC_INTERFACE) != 0;
		String kind = !isInterface ? "class" : changes.stream().allMatch(Change::isAccessor) ? "accessor" : "interface";
		int priority = Annotations.getValue(mixin, "priority", config.mixinPriority());
		return new ModMixin(config.mod(), config.name(), node.name.replace('/', '.'), kind, targets, priority, interfaces, fields, changes);
	}

	private static Change change(ClassNode node, MethodNode method, List<String> targets, Map<String, String> refmap) {
		AnnotationNode annotation = mixinAnnotation(method);
		String text = annotation == null ? null : AnnotationText.ofMethod(annotation, method, refmap);
		CodeHash code = new CodeHash(node, method, targets + " " + text + AnnotationText.ofParameters(method, refmap));
		List<Selector> selectors = new ArrayList<>();
		int expect = 1;

		if (annotation != null && isInjector(annotation)) {
			for (String name : Annotations.<String>getValue(annotation, "method", true)) selectors.add(Selector.of(name, refmap));
			if (Annotations.getValue(annotation, "target") != null) selectors.add(new Selector("@Desc", null));
			expect = Annotations.getValue(annotation, "expect", 1);
		}

		return new Change(method.name, method.desc, text, selectors, expect, code.helpers().stream().map(helper -> helper.name + helper.desc).toList(), code.digits());
	}

	/** What says how Mixin treats the method, or null for a method that is only added. */
	private static AnnotationNode mixinAnnotation(MethodNode method) {
		if (method.visibleAnnotations == null) return null;

		for (AnnotationNode annotation : method.visibleAnnotations) {
			if (isInjector(annotation) || GENERATED.contains(annotation.desc) || annotation.desc.equals(OVERWRITE)) return annotation;
		}

		return null;
	}

	/** Also true for injectors of other libraries: all of them name their target methods in the same way. */
	static boolean isInjector(AnnotationNode annotation) {
		return Annotations.getValue(annotation, "method") instanceof List<?> || Annotations.getValue(annotation, "target") instanceof List<?>;
	}

	/** Without debug information and frames, which must never decide anything. */
	static ClassNode parse(ClassReader reader) {
		ClassNode ret = new ClassNode();
		reader.accept(ret, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
		return ret;
	}
}
