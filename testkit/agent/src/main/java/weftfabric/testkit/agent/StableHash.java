/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.agent;

/**
 * Marks a class whose {@code hashCode()} never changes and is the same in every JVM. Then maps and sets that compare by
 * identity use it as well, so that they always have the same order.
 */
public interface StableHash {
}
