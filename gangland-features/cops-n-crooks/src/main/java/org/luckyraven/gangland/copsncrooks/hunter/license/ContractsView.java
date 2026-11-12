package org.luckyraven.gangland.copsncrooks.hunter.license;

import org.bukkit.entity.Player;
import org.luckyraven.gangland.copsncrooks.hunter.HunterMessages;
import org.luckyraven.keystone.inventory.InventoryService;

import java.util.UUID;

/**
 * The contract list of {@code /glw hunter contracts} (0.22.0, P-LIC-2): a Keystone chest menu with one head per
 * eligible target; clicking one takes the contract.
 *
 * @since 0.22.0
 */
public final class ContractsView {

	public ContractsView(InventoryService inventoryService, Contracts contracts, HunterCompass compass,
	                     HunterMessages messages) {
	}

	/** Opens the list for {@code hunter}; a hunter with no eligible target is told so instead. */
	public void open(Player hunter) {
		throw new UnsupportedOperationException("TDD stub");
	}

	/** A click on a target's head: takes the contract, answers the hunter, gives the compass on success. */
	void pick(Player hunter, UUID target) {
		throw new UnsupportedOperationException("TDD stub");
	}
}
