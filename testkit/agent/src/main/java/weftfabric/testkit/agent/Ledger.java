/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.agent;

import java.io.IOException;
import java.lang.instrument.ClassFileTransformer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.ProtectionDomain;
import java.util.HexFormat;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentSkipListMap;

/** One line per class outside the JDK: name, class loader and the hash of the bytes that the JVM got, after all mixins. */
public final class Ledger implements ClassFileTransformer {
	private static final Map<String, String> LINES = new ConcurrentSkipListMap<>();

	Ledger() {
	}

	@Override
	public byte[] transform(ClassLoader loader, String name, Class<?> type, ProtectionDomain domain, byte[] bytes) {
		if (name != null && loader != null && loader != ClassLoader.getPlatformClassLoader()) {
			String kind = loader.getClass().getName();
			LINES.put(name.replace('/', '.') + " " + kind.substring(kind.lastIndexOf('.') + 1), hash(bytes));
		}

		return null;
	}

	/** Records that a class cannot be loaded. This must be the same on every arm too. */
	public static void failed(String name, Throwable problem) {
		LINES.put(name + " -", problem.toString().replaceAll("\\s+", " "));
	}

	/** Fails if it knows nothing about one of these classes, because an incomplete ledger looks equal too easily. */
	public static void write(Path file, Set<String> expected) throws IOException {
		StringBuilder text = new StringBuilder();
		Set<String> missing = new TreeSet<>(expected);

		LINES.forEach((key, value) -> {
			missing.remove(key.substring(0, key.indexOf(' ')));
			text.append(key).append(' ').append(value).append('\n');
		});

		if (!missing.isEmpty()) {
			throw new IllegalStateException(missing.size() + " classes were not recorded, for example " + missing.iterator().next());
		}

		Files.writeString(file, text);
	}

	private static String hash(byte[] bytes) {
		try {
			return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
		} catch (NoSuchAlgorithmException e) {
			throw new IllegalStateException(e);
		}
	}
}
