/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.areas;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.concurrent.ConcurrentLinkedQueue;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.dedicated.DedicatedServer;
import net.minecraft.server.level.GenerationChunkHolder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatus;

/** Objects of the game that a test only hands around. Their constructors would need a whole server. */
final class Hollow {
	private static final sun.misc.Unsafe UNSAFE;
	private static final Method COMPLETE;

	static {
		try {
			Field field = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
			field.setAccessible(true);
			UNSAFE = (sun.misc.Unsafe) field.get(null);
			COMPLETE = GenerationChunkHolder.class.getDeclaredMethod("completeFuture", ChunkStatus.class, ChunkAccess.class);
			COMPLETE.setAccessible(true);
		} catch (ReflectiveOperationException e) {
			throw new LinkageError(e.getMessage(), e);
		}
	}

	private Hollow() { }

	/** All fields are null or 0. */
	static <T> T make(Class<T> type) {
		try {
			return type.cast(UNSAFE.allocateInstance(type));
		} catch (InstantiationException e) {
			throw new IllegalArgumentException(type.getName(), e);
		}
	}

	/** A level that only has a name. */
	static ServerLevel level(String name) {
		ServerLevel level = make(ServerLevel.class);
		set(level, "dimension", ResourceKey.create(Registries.DIMENSION, ResourceLocation.withDefaultNamespace(name)));
		return level;
	}

	/** A server that only knows which thread runs it, and that can keep tasks for later. */
	static DedicatedServer server(Thread thread) {
		DedicatedServer server = make(DedicatedServer.class);
		set(server, "serverThread", thread);
		set(server, "pendingRunnables", new ConcurrentLinkedQueue<>());
		return server;
	}

	/** Also fields that the class has from its parents. */
	static void set(Object owner, String name, Object value) {
		for (Class<?> type = owner.getClass(); type != null; type = type.getSuperclass()) {
			for (Field field : type.getDeclaredFields()) {
				if (!field.getName().equals(name)) continue;

				try {
					field.setAccessible(true);
					field.set(owner, value);
					return;
				} catch (IllegalAccessException e) {
					throw new IllegalStateException(name, e);
				}
			}
		}

		throw new IllegalArgumentException(owner.getClass() + " has no field " + name);
	}

	/** A chunk gets to its next stage. */
	static void complete(GenerationChunkHolder holder, ChunkStatus stage, ChunkAccess chunk) {
		try {
			COMPLETE.invoke(holder, stage, chunk);
		} catch (ReflectiveOperationException e) {
			throw new IllegalStateException(stage.toString(), e);
		}
	}
}
