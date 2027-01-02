/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.faults;

import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;

final class Transactions {
	private Transactions() {
	}

	static void during(Runnable work) {
		try (Transaction transaction = Transaction.openOuter()) {
			work.run();
			transaction.commit();
		}
	}
}
