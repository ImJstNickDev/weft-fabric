/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.agent;

import java.lang.instrument.ClassFileTransformer;
import java.lang.instrument.Instrumentation;
import java.nio.ByteBuffer;
import java.security.ProtectionDomain;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.random.RandomGeneratorFactory;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * Sends every unseeded source of randomness to {@link Streams}, and gives everything that is sorted by memory addresses a
 * fixed order: in the JDK and in fastutil, so that it works for all mods without touching them, and in the one class of
 * Minecraft that makes its own seeds. In all others only the start of a class is different, see {@link Streams#enterClass}.
 */
final class Patches implements ClassFileTransformer, Opcodes {
	private static final String STREAMS = "weftfabric/testkit/agent/Streams";
	private static final int API = ASM9;
	/** The start value of the counter that Minecraft mixes with the clock to get a seed. */
	private static final long UNIQUIFIER = 8682522807148012L;
	private static final String MINECRAFT = "the seeds of Minecraft";
	private static final String START = "<clinit>";
	/** The same eight letters, as they stand in a class file. */
	private static final long START_LETTERS = 0x3C636C696E69743EL;
	private static final List<String> GENERATORS = generators();
	private static final List<String> NOT_OF_THE_GAME = List.of("java/", "javax/", "jdk/", "sun/", "com/sun/", "weftfabric/testkit/");

	private final Map<String, Consumer<MethodVisitor>> bodies = new HashMap<>();
	private final Map<String, Consumer<MethodVisitor>> instructions = new HashMap<>();
	private final Set<String> classes = new HashSet<>(Set.of("java/lang/Class", "java/lang/Enum", "java/util/IdentityHashMap"));
	private final Set<String> done = ConcurrentHashMap.newKeySet();

	Patches() {
		bodies.put("java/util/Random.<init>()V", code -> {
			constructWithSeed(code, "java/util/Random");
			code.visitVarInsn(ALOAD, 0);
			callStreams(code, "created", "(Ljava/util/Random;)V");
			code.visitInsn(RETURN);
		});

		for (String generator : GENERATORS) {
			bodies.put(generator + ".<init>()V", code -> {
				constructWithSeed(code, generator);
				code.visitInsn(RETURN);
			});
		}

		bodies.put("java/lang/Math.random()D", Patches::nextDouble);
		bodies.put("java/lang/StrictMath.random()D", Patches::nextDouble);
		bodies.put("java/util/Collections.shuffle(Ljava/util/List;)V", code -> {
			code.visitVarInsn(ALOAD, 0);
			callStreams(code, "random", "()Ljava/util/Random;");
			code.visitMethodInsn(INVOKESTATIC, "java/util/Collections", "shuffle", "(Ljava/util/List;Ljava/util/Random;)V", false);
			code.visitInsn(RETURN);
		});
		bodies.put("java/util/concurrent/ThreadLocalRandom.nextSeed()J", Patches::nextSeed);
		bodies.put("java/security/SecureRandom.nextBytes([B)V", code -> {
			code.visitVarInsn(ALOAD, 1);
			callStreams(code, "nextBytes", "([B)V");
			code.visitInsn(RETURN);
		});

		// in enums and in all maps and sets that compare by identity
		instructions.put("java/lang/System.identityHashCode", code -> callStreams(code, "hash", "(Ljava/lang/Object;)I"));
		// the JVM sorts the methods of a class by the addresses of their names
		instructions.put("java/lang/Class.getDeclaredMethods0", code -> {
			code.visitMethodInsn(INVOKEVIRTUAL, "java/lang/Class", "getDeclaredMethods0", "(Z)[Ljava/lang/reflect/Method;", false);
			code.visitMethodInsn(INVOKESTATIC, "weftfabric/testkit/agent/MethodOrder", "sort", "([Ljava/lang/reflect/Method;)[Ljava/lang/reflect/Method;", false);
		});
		// iteration order of Set.of and Map.of, a new one in every JVM; only read by iterators, so it may change at any time
		instructions.put("java/util/ImmutableCollections.SALT32L", code -> code.visitLdcInsn(0x5EEDL));
		instructions.put("java/util/ImmutableCollections.REVERSE", code -> code.visitInsn(ICONST_0));

		for (String member : bodies.keySet()) {
			classes.add(classOf(member));
		}
	}

	/** Every generator that takes its own seed from a counter that all threads share. */
	private static List<String> generators() {
		List<String> names = new ArrayList<>(List.of("java/util/SplittableRandom"));
		RandomGeneratorFactory.all().map(RandomGeneratorFactory::create).map(generator -> generator.getClass().getName().replace('.', '/'))
				.filter(name -> name.startsWith("jdk/")).forEach(names::add);
		return names;
	}

	/** Changes the classes of the JDK now and fails if one of them does not look as expected. */
	void install(Instrumentation instrumentation) throws Exception {
		instrumentation.addTransformer(this, true);
		Set<String> expected = new HashSet<>(bodies.keySet());
		expected.addAll(instructions.keySet());

		for (String member : bodies.keySet()) {
			Class.forName(classOf(member).replace('/', '.'), true, ClassLoader.getSystemClassLoader());
		}

		Set.copyOf(List.of(1, 2, 3)).forEach(number -> { }); // loads the iterators of the immutable collections

		for (Class<?> type : instrumentation.getAllLoadedClasses()) {
			if (isTarget(type.getName().replace('.', '/'))) {
				instrumentation.retransformClasses(type);
			}
		}

		expected.removeAll(done);

		if (!expected.isEmpty()) {
			throw new IllegalStateException("not found in this JDK: " + expected);
		}
	}

	boolean isMinecraftDone() {
		return done.contains(MINECRAFT);
	}

	private boolean isTarget(String name) {
		return classes.contains(name) || name.startsWith("java/util/ImmutableCollections") || name.startsWith("it/unimi/dsi/fastutil/objects/Reference");
	}

	private static String classOf(String member) {
		return member.substring(0, member.indexOf('.'));
	}

	@Override
	public byte[] transform(ClassLoader loader, String name, Class<?> type, ProtectionDomain domain, byte[] bytes) {
		if (name == null) {
			return null;
		}

		boolean minecraft = name.startsWith("net/minecraft/") && contains(bytes, UNIQUIFIER);
		boolean other = !minecraft && !isTarget(name);

		if (other && !(isOfTheGame(name) && contains(bytes, START_LETTERS))) {
			return null;
		}

		try {
			ClassReader reader = new ClassReader(bytes);
			ClassWriter writer = new ClassWriter(reader, ClassWriter.COMPUTE_MAXS);
			reader.accept(minecraft ? new Minecraft(writer) : other ? new Starting(writer, name) : new Jdk(writer, name), 0);
			return writer.toByteArray();
		} catch (Throwable problem) {
			throw fail(name, problem);
		}
	}

	/** Ends the run, because the JVM would swallow the problem and go on with the unchanged class. */
	static RuntimeException fail(String className, Throwable problem) {
		System.out.println("weft-testkit: the agent cannot change " + className);
		problem.printStackTrace();
		System.out.flush();
		Runtime.getRuntime().halt(1);
		return new IllegalStateException(problem);
	}

	/** Minecraft, its libraries and all mods. Not the JDK, and not ourselves. */
	static boolean isOfTheGame(String className) {
		return className != null && NOT_OF_THE_GAME.stream().noneMatch(className::startsWith);
	}

	private static boolean contains(byte[] bytes, long constant) {
		ByteBuffer buffer = ByteBuffer.wrap(bytes);

		for (int i = 0; i + Long.BYTES <= bytes.length; i++) {
			if (buffer.getLong(i) == constant) {
				return true;
			}
		}

		return false;
	}

	private static void constructWithSeed(MethodVisitor code, String owner) {
		code.visitVarInsn(ALOAD, 0);
		callStreams(code, "nextSeed", "()J");
		code.visitMethodInsn(INVOKESPECIAL, owner, "<init>", "(J)V", false);
	}

	private static void nextSeed(MethodVisitor code) {
		callStreams(code, "nextSeed", "()J");
		code.visitInsn(LRETURN);
	}

	private static void nextDouble(MethodVisitor code) {
		callStreams(code, "random", "()Ljava/util/Random;");
		code.visitMethodInsn(INVOKEVIRTUAL, "java/util/Random", "nextDouble", "()D", false);
		code.visitInsn(DRETURN);
	}

	private static void callStreams(MethodVisitor code, String name, String descriptor) {
		code.visitMethodInsn(INVOKESTATIC, STREAMS, name, descriptor, false);
	}

	private static void write(MethodVisitor code, Consumer<MethodVisitor> body) {
		code.visitCode();
		body.accept(code);
		code.visitMaxs(0, 0);
		code.visitEnd();
	}

	private static final class Starting extends ClassVisitor {
		private final String owner;

		private Starting(ClassVisitor next, String owner) {
			super(API, next);
			this.owner = owner;
		}

		@Override
		public MethodVisitor visitMethod(int access, String name, String descriptor, String signature, String[] exceptions) {
			MethodVisitor code = super.visitMethod(access, name, descriptor, signature, exceptions);
			if (!name.equals(START)) return code;

			return new MethodVisitor(API, code) {
				@Override
				public void visitCode() {
					super.visitCode();
					visitLdcInsn(owner);
					callStreams(mv, "enterClass", "(Ljava/lang/String;)V");
				}

				@Override
				public void visitInsn(int opcode) {
					if (opcode == RETURN) callStreams(mv, "leaveClass", "()V");
					super.visitInsn(opcode);
				}
			};
		}
	}

	private final class Jdk extends ClassVisitor {
		private final String owner;

		private Jdk(ClassVisitor next, String owner) {
			super(API, next);
			this.owner = owner;
		}

		@Override
		public MethodVisitor visitMethod(int access, String name, String descriptor, String signature, String[] exceptions) {
			MethodVisitor code = super.visitMethod(access, name, descriptor, signature, exceptions);
			String key = owner + "." + name + descriptor;
			Consumer<MethodVisitor> body = bodies.get(key);

			if (body != null) {
				write(code, body);
				done.add(key);
				return null;
			}

			return new MethodVisitor(API, code) {
				@Override
				public void visitFieldInsn(int opcode, String fieldOwner, String fieldName, String fieldDescriptor) {
					if (opcode != GETSTATIC || !replace(fieldOwner + "." + fieldName)) {
						super.visitFieldInsn(opcode, fieldOwner, fieldName, fieldDescriptor);
					}
				}

				@Override
				public void visitMethodInsn(int opcode, String methodOwner, String methodName, String methodDescriptor, boolean isInterface) {
					if (!replace(methodOwner + "." + methodName)) {
						super.visitMethodInsn(opcode, methodOwner, methodName, methodDescriptor, isInterface);
					}
				}

				private boolean replace(String member) {
					Consumer<MethodVisitor> instruction = instructions.get(member);

					if (instruction == null) {
						return false;
					}

					instruction.accept(mv);
					done.add(member);
					return true;
				}
			};
		}
	}

	/** RandomSupport.generateUniqueSeed has another name in production, but it is the only {@code static long} without parameters. */
	private final class Minecraft extends ClassVisitor {
		private Minecraft(ClassVisitor next) {
			super(API, next);
		}

		@Override
		public MethodVisitor visitMethod(int access, String name, String descriptor, String signature, String[] exceptions) {
			MethodVisitor code = super.visitMethod(access, name, descriptor, signature, exceptions);

			if (!descriptor.equals("()J")) {
				return code;
			}

			write(code, Patches::nextSeed);
			done.add(MINECRAFT);
			return null;
		}
	}
}
