package org.luckyraven.gangland.copsncrooks.listener.police;

import lombok.CustomLog;
import lombok.RequiredArgsConstructor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.EntityToggleGlideEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.*;
import org.bukkit.event.player.*;
import org.bukkit.event.vehicle.VehicleEnterEvent;
import org.bukkit.event.vehicle.VehicleExitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.luckyraven.gangland.copsncrooks.detainment.DetainmentService;
import org.luckyraven.gangland.copsncrooks.detainment.DetainmentState;
import org.luckyraven.gangland.copsncrooks.detainment.intake.JailIntakeService;
import org.luckyraven.gangland.copsncrooks.detainment.inventory.SeizedInventoryService;
import org.luckyraven.gangland.copsncrooks.detainment.paperwork.DetainmentGuiAccess;
import org.luckyraven.gangland.copsncrooks.detainment.paperwork.PaperworkItemFactory;
import org.luckyraven.gangland.copsncrooks.detainment.paperwork.PaperworkView;
import org.luckyraven.gangland.copsncrooks.detainment.transit.TransitService;
import org.luckyraven.gangland.copsncrooks.jail.JailService;
import org.luckyraven.gangland.core.downed.PlayerUndownedEvent;
import org.luckyraven.gangland.events.vehicle.CarMoveEvent;
import org.luckyraven.keystone.bean.listener.ListenerHandler;
import org.luckyraven.bartizan.api.event.WeaponShootEvent;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@CustomLog
@ListenerHandler
@RequiredArgsConstructor
public class DetainmentListener implements Listener {

	private final DetainmentService    detainmentService;
	private final JailService          jailService;
	private final TransitService       transitService;
	private final PaperworkItemFactory paperworkItemFactory;
	private final PaperworkView        paperworkView;
	private final JailIntakeService    jailIntake;
	/** 0.23.2: join retry of a held snapshot, death-commit bookkeeping. */
	private final SeizedInventoryService seizedInventoryService;

	private static boolean isOwnInventoryClick(InventoryClickEvent event) {
		// The native player inventory view is the CRAFTING type (2x2 grid + armour + hotbar + main).
		// When it's open, the clicked inventory is always the player's own — any external inventory (chest, trader)
		// would be a different view type.
		return event.getView().getType() == InventoryType.CRAFTING;
	}

	/** The plain restraint block: nothing for a free player, else the event is cancelled and the visuals tick. */
	private void blockWhileRestrained(Player player, Cancellable event) {
		if (!detainmentService.isRestrained(player)) return;

		event.setCancelled(true);
		detainmentService.tickVisuals(player);
	}

	@EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
	public void onWeaponShoot(WeaponShootEvent event) {
		if (!(event.getShooter() instanceof Player player)) return;
		if (!detainmentService.isRestrained(player)) return;

		event.setCancelled(true);
	}

	@EventHandler(priority = EventPriority.MONITOR)
	public void onJoin(PlayerJoinEvent event) {
		detainmentService.handleJoin(event.getPlayer());
		transitService.resumeOnJoin(event.getPlayer());
		// A restore that failed keeps the snapshot; a player back to NORMAL retries it (a cuffed or jailed one stays seized).
		if (detainmentService.getState(event.getPlayer()) == DetainmentState.NORMAL &&
		    seizedInventoryService.has(event.getPlayer().getUniqueId())) {
			seizedInventoryService.restore(event.getPlayer());
		}
	}

	@EventHandler(priority = EventPriority.MONITOR)
	public void onQuit(PlayerQuitEvent event) {
		detainmentService.handleQuit(event.getPlayer());
		DetainmentGuiAccess.revoke(event.getPlayer().getUniqueId());
	}

	/**
	 * Deliberately mutates the event at MONITOR (the shipped ordering, not to be changed): the drops list was filled
	 * before the event, the server clears the inventory after it, and the intake already ran inside {@code commitNow}.
	 * So once this death seized his items they leave the drops (they come back at release) and keep-inventory is set,
	 * which keeps the Paperwork given during the event. A death that seized nothing drops as vanilla.
	 */
	@EventHandler(priority = EventPriority.MONITOR)
	public void onDeath(PlayerDeathEvent event) {
		Player player = event.getEntity();
		if (!detainmentService.isHandcuffed(player)) {
			// A jailed death keeps no seizure, but its live Paperwork must not drop (T-1236).
			event.getDrops().removeIf(paperworkItemFactory::isPaperwork);
			return;
		}

		UUID id  = player.getUniqueId();
		boolean had = seizedInventoryService.has(id);
		// Copies, never the live stacks: getContents already holds the armour and the offhand.
		List<ItemStack> remembered = new ArrayList<>();
		for (ItemStack stack : player.getInventory().getContents()) {
			if (stack != null && stack.getType() != Material.AIR) remembered.add(stack.clone());
		}

		// Death short-circuits the transit timer so respawn lands the player inside jail with items seized.
		transitService.commitNow(player);

		boolean stored  = !had && seizedInventoryService.has(id);
		int     removed = 0;
		if (stored) {
			// List.remove(Object) removes one equal stack per call, so a drop another plugin added stays.
			for (ItemStack item : remembered) {
				if (event.getDrops().remove(item)) removed++;
			}
			event.setKeepInventory(true);
		}

		int before = event.getDrops().size();
		event.getDrops().removeIf(paperworkItemFactory::isPaperwork);
		removed += before - event.getDrops().size();

		log.debug("DEATHCOMMIT {} seized={} dropsRemoved={}", player.getName(), stored, removed);
	}

	@EventHandler(priority = EventPriority.MONITOR)
	public void onRespawn(PlayerRespawnEvent event) {
		Player player = event.getPlayer();

		// A player released on the death screen skips the dead-player restore: give the held snapshot back here.
		if (detainmentService.getState(player) == DetainmentState.NORMAL &&
		    seizedInventoryService.has(player.getUniqueId())) {
			seizedInventoryService.restore(player);
		}

		if (!detainmentService.isJailed(player)) return;

		var jail = jailService.getJailRegistry().getJailLocation(player.getUniqueId());
		if (jail != null) event.setRespawnLocation(jail);

		detainmentService.handleRespawn(player);

		// The server clears the inventory after the death event and can take the Paperwork with it: re-issue one.
		// getContents covers the main inventory, the armour and the offhand, so a held one is never doubled.
		boolean holdsPaperwork = Arrays.stream(player.getInventory().getContents())
		                                .anyMatch(paperworkItemFactory::isPaperwork);
		if (!holdsPaperwork) {
			JailIntakeService.placeOrDrop(player, paperworkItemFactory.create());
			log.debug("PAPERWORK_REISSUE {}", player.getName());
		}
	}

	/**
	 * A downed player wakes up through {@code performRespawn} (a hospital teleport, no {@code PlayerRespawnEvent}), so
	 * the jail override above never runs for him. A handcuffed one is committed here as a death-commit: the ward bill
	 * charged on this same event is his one charge, so no sheet (Ruling R48). A jailed one is put back in jail.
	 */
	@EventHandler(priority = EventPriority.MONITOR)
	public void onUndowned(PlayerUndownedEvent event) {
		Player player = event.getPlayer();

		if (detainmentService.isHandcuffed(player)) {
			transitService.cancel(player);
			jailIntake.admit(player, true);
		}

		if (!detainmentService.isJailed(player)) return;

		var jail = jailService.getJailRegistry().getJailLocation(player.getUniqueId());
		if (jail != null) player.teleport(jail);

		detainmentService.handleRespawn(player);
	}

	@EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
	public void onMove(PlayerMoveEvent event) {
		Player player = event.getPlayer();

		if (!detainmentService.isRestrained(player)) return;
		if (event.getTo() == null) return;

		if (event.getFrom().getX() == event.getTo().getX() && event.getFrom().getY() == event.getTo().getY() &&
		    event.getFrom().getZ() == event.getTo().getZ()) {
			return;
		}

		player.setSprinting(false);
		detainmentService.tickVisuals(player);
	}

	@EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
	public void onInventoryOpen(InventoryOpenEvent event) {
		if (!(event.getPlayer() instanceof Player player)) return;
		if (!detainmentService.isRestrained(player)) return;
		if (DetainmentGuiAccess.isAuthorized(player.getUniqueId())) return;

		event.setCancelled(true);
		player.closeInventory();
		detainmentService.tickVisuals(player);
	}

	@EventHandler(priority = EventPriority.MONITOR)
	public void onInventoryClose(InventoryCloseEvent event) {
		if (!(event.getPlayer() instanceof Player player)) return;
		DetainmentGuiAccess.revoke(player.getUniqueId());
	}

	@EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
	public void onInventoryClick(InventoryClickEvent event) {
		if (!(event.getWhoClicked() instanceof Player player)) return;
		if (!detainmentService.isRestrained(player)) return;

		// While jailed, allow the player to click around their own inventory so they can grab the paperwork item.
		if (detainmentService.isJailed(player) && isOwnInventoryClick(event)) return;

		event.setCancelled(true);
		detainmentService.tickVisuals(player);
	}

	@EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
	public void onInventoryDrag(InventoryDragEvent event) {
		if (!(event.getWhoClicked() instanceof Player player)) return;
		if (!detainmentService.isRestrained(player)) return;

		if (detainmentService.isJailed(player) &&
		    event.getView().getType() == InventoryType.CRAFTING) return;

		event.setCancelled(true);
		detainmentService.tickVisuals(player);
	}

	@EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
	public void onCraft(CraftItemEvent event) {
		if (!(event.getWhoClicked() instanceof Player player)) return;
		blockWhileRestrained(player, event);
	}

	@EventHandler(priority = EventPriority.HIGHEST)
	public void onInteract(PlayerInteractEvent event) {
		Player player = event.getPlayer();

		if (!detainmentService.isRestrained(player)) return;

		Action action = event.getAction();
		if (action != Action.RIGHT_CLICK_AIR && action != Action.RIGHT_CLICK_BLOCK &&
		    action != Action.LEFT_CLICK_AIR && action != Action.LEFT_CLICK_BLOCK && action != Action.PHYSICAL) {
			return;
		}

		// Right-click on paperwork item → open PaperworkView (bypasses the normal restraint cancellation).
		if (detainmentService.isJailed(player) &&
		    (action == Action.RIGHT_CLICK_AIR || action == Action.RIGHT_CLICK_BLOCK)) {
			ItemStack inHand = event.getItem();
			if (paperworkItemFactory.isPaperwork(inHand)) {
				event.setCancelled(true);
				paperworkView.open(player);
				return;
			}
		}

		// Left click on a block of the jailed player's own quarry starts the dig; cancelling it stops CraftBukkit
		// from ever firing BlockBreakEvent.
		if (detainmentService.isJailed(player) && action == Action.LEFT_CLICK_BLOCK &&
		    event.getClickedBlock() != null && detainmentService.canDigQuarry(player, event.getClickedBlock())) {
			return;
		}

		// 0.22.0 jailbreak: a jailed player's right click on the loose wall is not cancelled, so the restraint never ticks.
		if (detainmentService.isJailed(player) && action == Action.RIGHT_CLICK_BLOCK &&
		    event.getClickedBlock() != null && detainmentService.canJailbreakWall(player, event.getClickedBlock())) {
			return;
		}

		// T-1048: a jailed player may eat (chorus fruit teleports, so it stays denied). Right click on a block also
		// denies the block use, so the food is not placed or interacted with.
		if (detainmentService.isJailed(player) && (action == Action.RIGHT_CLICK_AIR || action == Action.RIGHT_CLICK_BLOCK)) {
			ItemStack held = event.getItem();
			if (held != null && held.getType().isEdible() && held.getType() != Material.CHORUS_FRUIT) {
				if (action == Action.RIGHT_CLICK_BLOCK) {
					event.setUseInteractedBlock(Event.Result.DENY);
				}
				return;
			}
		}

		event.setCancelled(true);
		detainmentService.tickVisuals(player);
	}

	/**
	 * 0.24.0: a restrained player gets into no gadget car, nor does one a cop is cuffing right now: he would drive off
	 * between two AI ticks. LOWEST, before the gadget module seats him on this click.
	 */
	@EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
	public void onBoardCar(PlayerInteractEntityEvent event) {
		Player player = event.getPlayer();
		boolean restrained = detainmentService.isRestrained(player);
		if (!restrained && !detainmentService.isBeingCuffed(player)) return;

		Optional<String> car = detainmentService.carType(event.getRightClicked());
		if (car.isEmpty()) return;

		event.setCancelled(true);
		// says it on his action bar; one who is only being cuffed has the wind-up title on his screen
		if (restrained) detainmentService.tickVisuals(player);
		// one click fires the event once per hand
		if (event.getHand() == EquipmentSlot.HAND) {
			log.debug("DRIVE_REFUSED {} by={} car={}", player.getName(), restrained ? "board" : "cuffing", car.get());
		}
	}

	/** 0.24.0: a restrained player who drives a gadget car all the same is taken out of it as soon as it moves. */
	@EventHandler
	public void onCarMove(CarMoveEvent event) {
		Player player = event.getDriver();
		if (!detainmentService.isRestrained(player)) return;

		log.debug("DRIVE_REFUSED {} by=steer car={}", player.getName(),
		          detainmentService.carType(event.getVehicle()).orElse("-"));
		detainmentService.takeOutOfVehicle(player, "steer");
	}

	@EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
	public void onInteractEntity(PlayerInteractEntityEvent event) {
		blockWhileRestrained(event.getPlayer(), event);
	}

	@EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
	public void onInteractAtEntity(PlayerInteractAtEntityEvent event) {
		blockWhileRestrained(event.getPlayer(), event);
	}

	@EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
	public void onArmorStandManipulate(PlayerArmorStandManipulateEvent event) {
		blockWhileRestrained(event.getPlayer(), event);
	}

	@EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
	public void onDrop(PlayerDropItemEvent event) {
		blockWhileRestrained(event.getPlayer(), event);
	}

	@EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
	public void onPickup(EntityPickupItemEvent event) {
		if (!(event.getEntity() instanceof Player player)) return;
		// 0.22.0 jailbreak: a jailed player may pick up a smuggled item (a thrown-in lockpick). Handcuffed players never reach canSmuggle.
		if (detainmentService.isJailed(player) && detainmentService.canSmuggle(player, event.getItem().getItemStack())) return;
		blockWhileRestrained(player, event);
	}

	@EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
	public void onBreak(BlockBreakEvent event) {
		blockWhileRestrained(event.getPlayer(), event);
	}

	@EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
	public void onPlace(BlockPlaceEvent event) {
		blockWhileRestrained(event.getPlayer(), event);
	}

	@EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
	public void onSwapHand(PlayerSwapHandItemsEvent event) {
		Player player = event.getPlayer();

		if (!detainmentService.isRestrained(player)) return;
		if (detainmentService.isJailed(player)) return;

		event.setCancelled(true);
		detainmentService.tickVisuals(player);
	}

	@EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
	public void onHeldSlotChange(PlayerItemHeldEvent event) {
		Player player = event.getPlayer();

		if (!detainmentService.isRestrained(player)) return;
		// Jailed players must be able to select the paperwork item via hotbar number keys.
		if (detainmentService.isJailed(player)) return;

		event.setCancelled(true);
		detainmentService.tickVisuals(player);
	}

	@EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
	public void onCommand(PlayerCommandPreprocessEvent event) {
		Player player = event.getPlayer();

		if (!detainmentService.isRestrained(player)) return;
		if (player.hasPermission(detainmentService.getCommandBypassPermission())) return;

		event.setCancelled(true);
		detainmentService.tickVisuals(player);
	}

	@EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
	public void onVehicleEnter(VehicleEnterEvent event) {
		if (!(event.getEntered() instanceof Player player)) return;
		blockWhileRestrained(player, event);
	}

	@EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
	public void onVehicleExit(VehicleExitEvent event) {
		if (!(event.getExited() instanceof Player player)) return;
		// 0.24.0: the police take him out, for the cuffs or for the move to the cell
		if (detainmentService.isLeavingVehicle(player)) return;
		blockWhileRestrained(player, event);
	}

	@EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
	public void onGlide(EntityToggleGlideEvent event) {
		if (!(event.getEntity() instanceof Player player)) return;
		blockWhileRestrained(player, event);
	}
}