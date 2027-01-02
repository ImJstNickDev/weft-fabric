/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.sharedstate;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/** The names that Mojang gave to classes, methods and fields. Mods and other code keep their own names. */
final class Names {
	private static final Pattern GAME = Pattern.compile("(method|field|comp|class)_\\d+");
	/** What the mixin library puts into names and what is different in every run, or with every other set of mods. */
	private static final Pattern RANDOM = Pattern.compile("(?<=\\$)(?!lambda)[a-z]{3}[0-9a-f]{3}(?=\\$)|(?<=^md)[0-9a-f]{6}(?=\\$)|(?<=\\$)[0-9a-f]{32}");
	private static final Pattern NUMBERED = Pattern.compile("md\\*\\$.*|.*mixinextras\\$(bridge|wrapped)\\$.*|org/spongepowered/asm/synthetic/.*");

	/** Internal name of a class to its name with dots. */
	private final Map<String, String> classes = new HashMap<>();
	private final Map<String, String> members = new HashMap<>();

	/** A star stands for what is different in every run. */
	static String withoutRandom(String name) {
		String stable = RANDOM.matcher(name).replaceAll("*");
		return NUMBERED.matcher(stable).matches() ? stable.replaceAll("\\$\\d+(?=\\$|$)", "\\$*") : stable;
	}

	/** Each line has the kind (c, m or f), the name in the recording and Mojang's name. */
	static Names read(Path file) throws IOException {
		Names names = new Names();

		for (String line : Files.readAllLines(file)) {
			String[] parts = line.split("\t");
			(parts[0].equals("c") ? names.classes : names.members).put(parts[1].replace('.', '/'), parts[2]);
		}

		return names;
	}

	/** In the tables a star stands for anything. */
	static Pattern pattern(String text) {
		return pattern(text, ".*");
	}

	/** The same for the name of a method, but "handle*" does not mean the code that a mixin has added with a name like "handler$abc000$mod$name". */
	static Pattern methodPattern(String text) {
		return pattern(text, text.equals("*") || text.contains("$") ? ".*" : "[^$]*");
	}

	private static Pattern pattern(String text, String star) {
		return Pattern.compile(Arrays.stream(text.split("\\*", -1)).map(Pattern::quote).collect(Collectors.joining(star)));
	}

	/** An inner class of a mod can sit in a class of the game, so only the outer part may have a name. */
	String of(String type) {
		String name = classes.get(type);
		if (name != null) return name;

		int inner = type.lastIndexOf('$');
		return inner > 0 && classes.containsKey(type.substring(0, inner)) ? classes.get(type.substring(0, inner)) + withoutRandom(type.substring(inner)) : type.replace('/', '.');
	}

	String of(FieldInfo field) {
		return member(field.name());
	}

	/** Class and method without parameters. */
	String of(MethodInfo method) {
		return of(method.owner.name) + "." + member(method.name);
	}

	String member(String name) {
		return withoutRandom(GAME.matcher(name).replaceAll(match -> Matcher.quoteReplacement(members.getOrDefault(match.group(), match.group()))));
	}
}
