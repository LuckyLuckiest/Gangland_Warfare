package org.luckyraven.gangland.copsncrooks.detainment.release;

import lombok.CustomLog;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.luckyraven.gangland.copsncrooks.combo.KillCombo;
import org.luckyraven.gangland.copsncrooks.detainment.DetainedPlayer;
import org.luckyraven.gangland.copsncrooks.detainment.DetainmentRegistry;
import org.luckyraven.gangland.copsncrooks.detainment.DetainmentService;
import org.luckyraven.gangland.copsncrooks.detainment.DetainmentState;
import org.luckyraven.gangland.copsncrooks.detainment.inventory.SeizedInventoryService;
import org.luckyraven.gangland.copsncrooks.detainment.paperwork.PaperworkItemFactory;
import org.luckyraven.gangland.copsncrooks.detainment.transit.TransitService;
import org.luckyraven.gangland.copsncrooks.wanted.WantedMessages;

/**
 * Single release point funneling every exit from detainment through the same sequence:
 * <ol>
 *   <li>Cancel any pending transit timer.</li>
 *   <li>Restore the seized inventory (no-op if none was taken).</li>
 *   <li>Strip any leftover Jail Paperwork items.</li>
 *   <li>Call {@link DetainmentService#release(Player)} to clear visuals and set state to NORMAL.</li>
 *   <li>Teleport to the jail's exit location, falling back to the configured waypoint. An {@link ReleaseReason#ESCAPED}
 *       release skips this: the escapee is released where he stands.</li>
 * </ol>
 * All admin and gameplay release paths should go through this rather than calling {@code DetainmentService.release}
 * directly, so none forget a step.
 */
@CustomLog
public class ReleasePipeline {

	private final DetainmentService      detainmentService;
	private final DetainmentRegistry     detainmentRegistry;
	private final SeizedInventoryService seizedInventoryService;
	private final TransitService         transitService;
	private final PaperworkItemFactory   paperworkItemFactory;
	private final ReleaseExitContract    exitContract;
	private final KillCombo              killCombo;
	private final WantedMessages         messages;

	public ReleasePipeline(DetainmentService detainmentService, DetainmentRegistry detainmentRegistry,
	                       SeizedInventoryService seizedInventoryService, TransitService transitService,
	                       PaperworkItemFactory paperworkItemFactory, ReleaseExitContract exitContract,
	                       KillCombo killCombo, WantedMessages messages) {
		this.detainmentService      = detainmentService;
		this.detainmentRegistry     = detainmentRegistry;
		this.seizedInventoryService = seizedInventoryService;
		this.transitService         = transitService;
		this.paperworkItemFactory   = paperworkItemFactory;
		this.exitContract           = exitContract;
		this.killCombo              = killCombo;
		this.messages               = messages;
	}

	public void release(Player player, ReleaseReason reason) {
		releaseWithExit(player, reason);
	}

	/**
	 * {@link #release} that also says where the player went, for the intake's NOCELL debug line.
	 *
	 * @return {@code jail}, {@code fallback}, {@code spawn} or {@code none} (not teleported)
	 * @since 0.23.2
	 */
	public String releaseWithExit(Player player, ReleaseReason reason) {
		if (player == null) return "none";

		DetainedPlayer detainedPlayer = detainmentRegistry.getDetainedPlayers().get(player.getUniqueId());
		Integer        jailId         = detainedPlayer == null ? null : detainedPlayer.getJailId();

		transitService.cancel(player);

		DetainmentState priorState = detainmentService.getState(player);
		// Items are only ever seized after transit commits, so a JAILED player is restored without asking; the has()
		// check is defensive: if someone ever seized while HANDCUFFED, still return them.
		if (priorState == DetainmentState.JAILED || seizedInventoryService.has(player.getUniqueId())) {
			seizedInventoryService.restore(player);
		}

		stripPaperwork(player);

		detainmentService.release(player);

		// Clear any lingering kill-combo tracking so a freshly released player starts with a clean slate.
		killCombo.resetCombo(player.getUniqueId());

		// An escapee is released where he stands; only a normal release goes back to the jail exit.
		if (reason != ReleaseReason.ESCAPED) {
			teleportToExit(player, jailId);
		}

		log.debug("Released {} via {}", player.getName(), reason);
		return "none"; // TDD stub (0.23.2 cnc232-arrest)
	}

	private void stripPaperwork(Player player) {
		PlayerInventory inventory = player.getInventory();
		ItemStack[]     contents  = inventory.getContents();

		for (int i = 0; i < contents.length; i++) {
			ItemStack stack = contents[i];
			if (stack == null) continue;
			if (paperworkItemFactory.isPaperwork(stack)) {
				inventory.setItem(i, null);
			}
		}
	}

	private void teleportToExit(Player player, Integer jailId) {
		if (jailId == null) return;
		Location exit = exitContract.resolveExit(jailId);
		if (exit == null) return;
		player.teleport(exit);
	}
}
