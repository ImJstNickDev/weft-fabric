/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.areas;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Collection;
import java.util.HexFormat;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.jetbrains.annotations.Nullable;

import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.fabricmc.loader.api.metadata.ModOrigin;

/**
 * Whether somebody has read all mods of this server. A mod that nobody knows may share something between areas, so with one the
 * areas do not run side by side. {@code tools/areas_mods.py} writes the list.
 */
final class KnownMods {
	static final String LIST = "/weft-fabric.areas-mods.txt";
	private static final int HASH_LENGTH = 16;

	private KnownMods() { }

	/** Null if all are known, otherwise what the owner has to read. */
	static @Nullable String findUnknown() throws IOException {
		try (InputStream list = KnownMods.class.getResourceAsStream(LIST)) {
			if (list == null) return "the list of known mods is missing";

			BufferedReader lines = new BufferedReader(new InputStreamReader(list, StandardCharsets.UTF_8));
			return findUnknown(jars(), hashes(lines.lines()), FabricLoader.getInstance().getConfigDir().resolve("weft-fabric").resolve("areas-mods.txt"));
		}
	}

	/** @param accepted the file in which the owner writes what he accepts */
	static @Nullable String findUnknown(Collection<Path> jars, Set<String> known, Path accepted) throws IOException {
		Set<String> own = Files.exists(accepted) ? hashes(Files.readAllLines(accepted).stream()) : Set.of();

		List<String> unknown = jars.parallelStream().map(jar -> hash(jar) + ' ' + jar.getFileName())
				.filter(line -> !known.contains(firstWord(line)) && !own.contains(firstWord(line))).sorted().toList();
		if (unknown.isEmpty()) return null;

		return "nobody has read these mods. If they may run beside other areas, write these lines into " + accepted + ": " + String.join(" | ", unknown);
	}

	/** The files of all mods, without the game, the loader, what lies inside of other jars, and the tools of the test bench. */
	private static List<Path> jars() {
		return FabricLoader.getInstance().getAllMods().stream().filter(mod -> mod.getOrigin().getKind() == ModOrigin.Kind.PATH && !isOurs(mod))
				.flatMap(mod -> mod.getOrigin().getPaths().stream()).filter(Files::isRegularFile).distinct().toList();
	}

	private static boolean isOurs(ModContainer mod) {
		String id = mod.getMetadata().getId();
		return mod.getMetadata().getType().equals("builtin") || id.equals("fabricloader") || id.startsWith("weft-");
	}

	private static Set<String> hashes(Stream<String> lines) {
		return lines.map(line -> firstWord(line.strip())).filter(word -> !word.isEmpty()).collect(Collectors.toSet());
	}

	private static String firstWord(String line) {
		int end = line.indexOf(' ');
		return end < 0 ? line : line.substring(0, end);
	}

	static String hash(Path file) {
		try (InputStream content = Files.newInputStream(file)) {
			MessageDigest digest = MessageDigest.getInstance("SHA-256");
			new DigestInputStream(content, digest).transferTo(OutputStream.nullOutputStream());
			return HexFormat.of().formatHex(digest.digest()).substring(0, HASH_LENGTH);
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		} catch (NoSuchAlgorithmException e) {
			throw new IllegalStateException(e); // every Java has it
		}
	}
}
