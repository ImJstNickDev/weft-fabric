/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.governance;

import java.io.IOException;

import org.spongepowered.asm.mixin.throwables.MixinError;

/**
 * Lets the JVM check the code of one class without making it real: the class and everything that the check needs is
 * defined here a second time and thrown away afterwards. The class loader of the game does not notice.
 */
final class TrialLoader extends ClassLoader {
	private final String name;
	private final byte[] bytes;
	private final ClassFiles.Source others;

	private TrialLoader(String name, byte[] bytes, ClassFiles.Source others) {
		super(ClassLoader.getPlatformClassLoader());
		this.name = name;
		this.bytes = bytes;
		this.others = others;
	}

	/** Returns null if the JVM accepts the class. {@code others} has all classes that it may refer to. */
	static LinkageError check(String name, byte[] bytes, ClassFiles.Source others) {
		try {
			Class<?> type = Class.forName(name, false, new TrialLoader(name, bytes, others));

			// these two make the JVM link the class, which is when it checks the code, but they run none of it
			if (type.isInterface()) {
				type.getDeclaredMethods();
			} else {
				type.getDeclaredConstructors();
			}

			return null;
		} catch (LinkageError e) {
			return e;
		} catch (ClassNotFoundException e) {
			throw new IllegalStateException(e); // this class is always there
		}
	}

	@Override
	protected Class<?> findClass(String className) throws ClassNotFoundException {
		byte[] found;

		try {
			found = className.equals(name) ? bytes : others.read(className);
		} catch (IOException | RuntimeException | MixinError e) {
			throw new ClassNotFoundException(className, e);
		}

		if (found == null) throw new ClassNotFoundException(className);
		return defineClass(className, found, 0, found.length);
	}
}
