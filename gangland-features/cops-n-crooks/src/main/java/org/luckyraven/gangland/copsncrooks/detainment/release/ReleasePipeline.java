package org.luckyraven.gangland.copsncrooks.detainment.release;

import lombok.CustomLog;
import org.bukkit.Location;
import org.bukkit.World;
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

import java.util.Map;

/**
 * Single release point funneling every exit from detainment through the same sequence:
 * <ol>
 *   <li>Cancel any pending transit timer.</li>
 *   <li>Strip any leftover Jail Paperwork items (before the restore, so the merge never keeps them).</li>
 *   <li>Restore the seized inventory (no-op if none was taken); a failed restore tells the player and logs an error.</li>
 *   <li>Call {@link DetainmentService#release(Player)} to clear visuals and set state to NORMAL.</li>
 *   <li>Teleport to the jail's exit location; a jail without an exit, or a {@link ReleaseReason#NO_CELL} release with no
 *       jail, uses the configured fallback exit chain and finally the world spawn. An {@link ReleaseReason#ESCAPED}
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

		// The paperwork goes first so the restore merge never sees it as an item gained in jail.
		stripPaperwork(player);

		String label;
		try {
			DetainmentState priorState = detainmentService.getState(player);
			// Items are only ever seized after transit commits, so a JAILED player is restored without asking; the has()
			// check is defensive: if someone ever seized while HANDCUFFED, still return them.
			boolean jailed = priorState == DetainmentState.JAILED;
			// A dead player's snapshot stays held: applying it inside the death event is wiped by the post-event clear, so
			// the join retry returns it (T-1282).
			if (!player.isDead() && (jailed || seizedInventoryService.has(player.getUniqueId()))) {
				seizedInventoryService.deferOverflow(player);
				boolean restored = seizedInventoryService.restore(player);
				// has() already said yes for a non-jailed player; a jailed one is asked only now that the restore failed.
				if (!restored && (!jailed || seizedInventoryService.has(player.getUniqueId()))) {
					player.sendMessage(messages.format(WantedMessages.Key.SEIZED_RESTORE_FAILED, Map.of()));
					log.error("Seized inventory of {} could not be restored (kept for retry)", player.getName());
				}
			}

			detainmentService.release(player);

			// Clear any lingering kill-combo tracking so a freshly released player starts with a clean slate.
			killCombo.resetCombo(player.getUniqueId());

			// An escapee is released where he stands; only a normal release goes back to the jail exit.
			label = reason == ReleaseReason.ESCAPED ? "none" : teleportToExit(player, jailId, reason);
		} finally {
			// The overflow lands where the player now stands (the exit, or the cell for an escapee).
			seizedInventoryService.dropOverflow(player);
		}

		log.debug("RELEASE {} reason={} exit={}", player.getName(), reason, label);
		return label;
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

	private String teleportToExit(Player player, Integer jailId, ReleaseReason reason) {
		Location target;
		String   label;
		if (jailId != null) {
			target = exitContract.resolveExit(jailId);
			label  = "jail";
			if (target == null) {
				log.warn("Jail {} has no exit: {} was released at the world spawn; set one with /glw jail setexit {}", jailId,
				         player.getName(), jailId);
			}
		} else if (reason == ReleaseReason.NO_CELL) {
			if (player.isDead()) return "none";
			target = exitContract.resolveFallbackExit();
			label  = "fallback";
		} else {
			return "none";
		}

		if (target == null) {
			World    world = player.getWorld();
			Location spawn = world == null ? null : world.getSpawnLocation();
			if (spawn == null) return "none";
			target = spawn;
			label  = "spawn";
		}

		player.teleport(target);
		return label;
	}
}
