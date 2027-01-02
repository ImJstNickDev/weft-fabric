/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.launch;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Says what a feature wants changed in the final code of the game and of mods, after all mixins, where several threads would
 * use the same field.
 *
 * <p>The annotations stand above the {@code @Shadow} members of a class that looks like a mixin with one target. This way the
 * build gives every member the name it has in the running game. The feature names the class under {@code shared}, and no mixin
 * config mentions it: nobody loads it, the loader reads it from its file.
 *
 * <p>Every number has to be exactly right, or the whole feature stays off and the log says what was found and where. All
 * code counts, also what mods put into a class, but not code of ours. Two places always keep the real field: the mixins of the
 * feature itself and the class named with {@code by}. Examples are in docs/architecture.md.
 */
public final class SharedState {
	private SharedState() { }

	/** The method becomes {@code synchronized}, with all handlers that are merged into it. */
	@Retention(RetentionPolicy.CLASS)
	@Target(ElementType.METHOD)
	public @interface Lock {
		/**
		 * How many methods of other mods belong to it: handlers, methods that they brought along and call, and the method itself
		 * if a mod added or replaced it. Nobody looks into other methods of the game that it calls.
		 */
		int handlers() default 0;
	}

	/** Every read and write of the field becomes a call of a static method of ours. */
	@Retention(RetentionPolicy.CLASS)
	@Target(ElementType.FIELD)
	public @interface Context {
		/** The public class with the methods. */
		Class<?> by();

		/** Its method {@code static T read(Owner object)}. {@code Owner} may be {@code Object}, and for a static field it is left out. */
		String read();

		int reads();

		/** Its method {@code static void write(Owner object, T value)}. Without it there must be no write at all. */
		String write() default "";

		/** A final field has none: what its constructor puts into it stays as it is. */
		int writes() default 0;
	}

	/** {@code Thread.currentThread()} in this method becomes a question to a static method of ours. */
	@Retention(RetentionPolicy.CLASS)
	@Target(ElementType.METHOD)
	public @interface Thread {
		/** The public class with the method. */
		Class<?> by();

		/** Its method {@code static Thread method(Owner object)}, without {@code object} if the changed method is static. */
		String method();

		int count();
	}

	/** Everything that is put into the field goes through a static method of ours first, which may return something else. */
	@Retention(RetentionPolicy.CLASS)
	@Target(ElementType.FIELD)
	public @interface Replace {
		/** The public class with the method. */
		Class<?> by();

		/** Its method {@code static T method(T original)}. {@code T} is exactly the type of the field. */
		String method();

		/** How many times the code puts something into the field, usually once in the constructor. */
		int count();
	}

	/** A static method of ours is called before every write of the field. Only for test builds. */
	@Retention(RetentionPolicy.CLASS)
	@Target(ElementType.FIELD)
	public @interface Check {
		/** The public class with the method. */
		Class<?> by();

		/** Its method {@code static void method(Owner object)}, without {@code object} for a static field. */
		String method();

		int count();
	}
}
