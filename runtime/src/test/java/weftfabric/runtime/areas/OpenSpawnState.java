/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.areas;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;
import java.util.Map;

import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;

import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.LocalMobCapCalculator;
import net.minecraft.world.level.NaturalSpawner.SpawnState;
import net.minecraft.world.level.PotentialCalculator;

/**
 * The numbers of mobs as the game has them. Mixins do not work in unit tests, so this does what those of {@code areas} do. Only the
 * game may make such an object, so the class of it is written here and put next to that of the game.
 */
record OpenSpawnState(int chunks, Object2IntOpenHashMap<MobCategory> mobs, PotentialCalculator charges, LocalMobCapCalculator nearPlayers) implements AreaSpawns.LevelNumbers {
	private static final String GAME = Type.getInternalName(SpawnState.class), NUMBERS = Type.getInternalName(AreaSpawns.LevelNumbers.class);
	private static final MethodHandle CONSTRUCTOR = writeClass();

	/** An object of the game that is also {@link AreaSpawns.LevelNumbers}. */
	static SpawnState create(int chunks, Object2IntOpenHashMap<MobCategory> mobs, PotentialCalculator charges, LocalMobCapCalculator nearPlayers) {
		try {
			return (SpawnState) CONSTRUCTOR.invoke(chunks, mobs, charges, nearPlayers, new OpenSpawnState(chunks, mobs, charges, nearPlayers));
		} catch (Throwable e) {
			throw new LinkageError(GAME, e);
		}
	}

	@Override
	public Object2IntOpenHashMap<MobCategory> weft$mobs() {
		return mobs;
	}

	@Override
	public PotentialCalculator weft$charges() {
		return charges;
	}

	@Override
	public LocalMobCapCalculator weft$nearPlayers() {
		return nearPlayers;
	}

	@Override
	public SpawnState weft$with(Object2IntOpenHashMap<MobCategory> otherMobs, PotentialCalculator otherCharges, LocalMobCapCalculator otherPlayers) {
		return create(chunks, otherMobs, otherCharges, otherPlayers);
	}

	/** A subclass that passes each question of the interface on to the object that it was made with. */
	private static MethodHandle writeClass() {
		String name = GAME + "Open", field = Type.getObjectType(NUMBERS).getDescriptor();
		String desc = Type.getConstructorDescriptor(SpawnState.class.getDeclaredConstructors()[0]);
		ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
		writer.visit(Opcodes.V21, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, name, null, GAME, new String[] {NUMBERS});
		writer.visitField(Opcodes.ACC_PRIVATE, "numbers", field, null, null);

		MethodVisitor code = writer.visitMethod(Opcodes.ACC_PUBLIC, "<init>", desc.replace(")", field + ")"), null, null);
		code.visitVarInsn(Opcodes.ALOAD, 0);
		code.visitVarInsn(Opcodes.ILOAD, 1);
		for (int parameter = 2; parameter <= 4; parameter++) code.visitVarInsn(Opcodes.ALOAD, parameter);
		code.visitMethodInsn(Opcodes.INVOKESPECIAL, GAME, "<init>", desc, false);
		code.visitVarInsn(Opcodes.ALOAD, 0);
		code.visitVarInsn(Opcodes.ALOAD, 5);
		code.visitFieldInsn(Opcodes.PUTFIELD, name, "numbers", field);
		code.visitInsn(Opcodes.RETURN);
		code.visitMaxs(0, 0);

		for (Method method : AreaSpawns.LevelNumbers.class.getMethods()) {
			code = writer.visitMethod(Opcodes.ACC_PUBLIC, method.getName(), Type.getMethodDescriptor(method), null, null);
			code.visitVarInsn(Opcodes.ALOAD, 0);
			code.visitFieldInsn(Opcodes.GETFIELD, name, "numbers", field);
			for (int parameter = 1; parameter <= method.getParameterCount(); parameter++) code.visitVarInsn(Opcodes.ALOAD, parameter);
			code.visitMethodInsn(Opcodes.INVOKEINTERFACE, NUMBERS, method.getName(), Type.getMethodDescriptor(method), true);
			code.visitInsn(Opcodes.ARETURN);
			code.visitMaxs(0, 0);
		}

		try {
			MethodHandles.Lookup game = MethodHandles.privateLookupIn(SpawnState.class, MethodHandles.lookup());
			Class<?> written = game.defineClass(writer.toByteArray());
			return game.unreflectConstructor(written.getDeclaredConstructors()[0]);
		} catch (IllegalAccessException e) {
			throw new LinkageError(name, e);
		}
	}

	static final class NearPlayers extends LocalMobCapCalculator implements AreaSpawns.PlayerNumbers {
		NearPlayers(ChunkMap chunks) {
			super(chunks);
		}

		@SuppressWarnings("unchecked")
		private static <T> T get(Class<?> type, String name, Object owner) {
			try {
				Field field = type.getDeclaredField(name);
				field.setAccessible(true);
				return (T) field.get(owner);
			} catch (ReflectiveOperationException e) {
				throw new LinkageError(name, e);
			}
		}

		@Override
		public List<ServerPlayer> weft$knownPlayers(long chunk) {
			return NearPlayers.<Long2ObjectMap<List<ServerPlayer>>>get(LocalMobCapCalculator.class, "playersNearChunk", this).get(chunk);
		}

		@Override
		public Object2IntMap<MobCategory> weft$mobsNear(ServerPlayer player) {
			Object counts = NearPlayers.<Map<ServerPlayer, ?>>get(LocalMobCapCalculator.class, "playerMobCounts", this).get(player);
			return counts == null ? null : get(counts.getClass(), "counts", counts);
		}
	}
}
