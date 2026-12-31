/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.badmods;

import java.io.BufferedOutputStream;
import java.io.DataOutputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.instrument.ClassFileTransformer;
import java.lang.instrument.Instrumentation;
import java.security.ProtectionDomain;

/** Java agent that writes every class to a file, in the form in which the class loader of the game defines it. */
public final class Recorder implements ClassFileTransformer {
	private final DataOutputStream output;

	private Recorder(DataOutputStream output) {
		this.output = output;
	}

	public static void premain(String file, Instrumentation instrumentation) throws IOException {
		instrumentation.addTransformer(new Recorder(new DataOutputStream(new BufferedOutputStream(new FileOutputStream(file)))));
	}

	@Override
	public synchronized byte[] transform(ClassLoader loader, String name, Class<?> redefined, ProtectionDomain domain, byte[] bytes) {
		if (loader == null || !loader.getClass().getSimpleName().equals("KnotClassLoader")) return null;

		try {
			output.writeUTF(name);
			output.writeInt(bytes.length);
			output.write(bytes);
			output.flush();
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}

		return null;
	}
}
