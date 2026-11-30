package org.luckyraven.gangland.copsncrooks.listener.hunter;

import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.copsncrooks.hunter.HunterSettings;
import org.luckyraven.gangland.copsncrooks.hunter.license.CaptureWindows;

import java.lang.reflect.Method;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 0.22.0 C-72: {@link CaptureWindowListener}. The licensed hunter's lethal hit on his contract target is cancelled and
 * opens the window (HIGH, below the core's HIGHEST downing); a non-lethal hit, a third player's hit or a disabled
 * licence opens nothing; inside the window the target takes no damage, cannot attack, move, run commands or teleport;
 * a quit or the hunter's death ends it.
 */
@DisplayName("CaptureWindowListener (C-72)")
class CaptureWindowListenerTest {

	private final UUID hunterId = UUID.fromString("00000000-0000-0000-0000-0000000000a1");
	private final UUID targetId = UUID.fromString("00000000-0000-0000-0000-0000000000b2");

	private final CaptureWindows        windows = mock(CaptureWindows.class);
	private final HunterSettings.Loader loader  = mock(HunterSettings.Loader.class);
	private final Player                hunter  = mock(Player.class);
	private final Player                target  = mock(Player.class);
	private CaptureWindowListener       listener;

	@BeforeEach
	void setUp() {
		when(hunter.getUniqueId()).thenReturn(hunterId);
		when(target.getUniqueId()).thenReturn(targetId);
		when(target.getHealth()).thenReturn(6.0);
		when(loader.get()).thenReturn(HunterSettings.DEFAULT);
		listener = new CaptureWindowListener(windows, loader);
	}

	private EntityDamageByEntityEvent hit(Player by, Player on, double finalDamage) {
		EntityDamageByEntityEvent event = mock(EntityDamageByEntityEvent.class);
		when(event.getDamager()).thenReturn(by);
		when(event.getEntity()).thenReturn(on);
		when(event.getFinalDamage()).thenReturn(finalDamage);
		return event;
	}

	@Test
	@DisplayName("onHit runs at NORMAL, before the core's HIGH EntityDamageListener, so neither the hit nor the postponed death is credited (T-1043)")
	void priorityIsNormal() throws NoSuchMethodException {
		Method onHit = CaptureWindowListener.class.getMethod("onHit", EntityDamageByEntityEvent.class);
		org.bukkit.event.EventHandler handler = onHit.getAnnotation(org.bukkit.event.EventHandler.class);

		assertTrue(handler != null, "onHit is an @EventHandler");
		assertEquals(org.bukkit.event.EventPriority.NORMAL, handler.priority());
		assertTrue(handler.ignoreCancelled());
	}

	@Test
	@DisplayName("the lethal hit of a hunter on his target: the window opens and the hit is cancelled (no death, no kill claim at the downing)")
	void lethalHitOpensTheWindow() {
		when(windows.open(hunter, target)).thenReturn(true);
		EntityDamageByEntityEvent event = hit(hunter, target, 8.0);

		listener.onHit(event);

		verify(windows).open(hunter, target);
		verify(event).setCancelled(true);
	}

	@Test
	@DisplayName("the window refuses (core capturable, not his target, spent): the hit is left alone for the core")
	void refusedWindowLeavesTheHit() {
		when(windows.open(hunter, target)).thenReturn(false);
		EntityDamageByEntityEvent event = hit(hunter, target, 8.0);

		listener.onHit(event);

		verify(event, never()).setCancelled(true);
	}

	@Test
	@DisplayName("a hit that does not kill (health 6, damage 5) opens nothing")
	void nonLethalHitOpensNothing() {
		EntityDamageByEntityEvent event = hit(hunter, target, 5.0);

		listener.onHit(event);

		verify(windows, never()).open(any(), any());
		verify(event, never()).setCancelled(true);
	}

	@Test
	@DisplayName("a mob, an arrow-less explosion or any non-player damager opens nothing")
	void nonPlayerDamagerOpensNothing() {
		EntityDamageByEntityEvent event = mock(EntityDamageByEntityEvent.class);
		when(event.getDamager()).thenReturn(mock(org.bukkit.entity.Zombie.class));
		when(event.getEntity()).thenReturn(target);
		when(event.getFinalDamage()).thenReturn(8.0);

		listener.onHit(event);

		verify(windows, never()).open(any(), any());
		verify(event, never()).setCancelled(true);
	}

	@Test
	@DisplayName("the licence switched off opens nothing")
	void disabledLicenceOpensNothing() {
		HunterSettings.License off = new HunterSettings.License(false, 5000, 7, 1800, 30, 5, 3, 0.25, 2500);
		when(loader.get()).thenReturn(new HunterSettings(true, "bounty_hunter", List.of(),
		                                                 new HunterSettings.Spawn(60, 90, 70), 600, 180, 4.0, off));

		listener.onHit(hit(hunter, target, 8.0));

		verify(windows, never()).open(any(), any());
	}

	@Test
	@DisplayName("inside the window a hit on the target is cancelled: he takes no further damage")
	void targetTakesNoDamageInTheWindow() {
		when(windows.isOpen(targetId)).thenReturn(true);
		EntityDamageByEntityEvent event = hit(hunter, target, 1.0);

		listener.onHit(event);

		verify(event).setCancelled(true);
		verify(windows, never()).open(any(), any());
	}

	@Test
	@DisplayName("inside the window the target's own hit on anybody is cancelled")
	void targetCannotAttack() {
		Player bystander = mock(Player.class);
		when(bystander.getUniqueId()).thenReturn(UUID.randomUUID());
		when(windows.isOpen(targetId)).thenReturn(true);
		EntityDamageByEntityEvent event = hit(target, bystander, 1.0);

		listener.onHit(event);

		verify(event).setCancelled(true);
	}

	@Test
	@DisplayName("environment damage (fall, fire, void) into an open window is cancelled")
	void environmentDamageIsCancelled() {
		when(windows.isOpen(targetId)).thenReturn(true);
		EntityDamageEvent event = mock(EntityDamageEvent.class);
		when(event.getEntity()).thenReturn(target);

		listener.onDamage(event);

		verify(event).setCancelled(true);
	}

	@Test
	@DisplayName("damage to a player outside any window is not touched")
	void outsideTheWindowNothing() {
		when(windows.isOpen(targetId)).thenReturn(false);
		EntityDamageEvent event = mock(EntityDamageEvent.class);
		when(event.getEntity()).thenReturn(target);

		listener.onDamage(event);

		verify(event, never()).setCancelled(true);
	}

	@Test
	@DisplayName("the target cannot move, run a command or teleport inside the window")
	void targetIsHeldStill() {
		when(windows.isOpen(targetId)).thenReturn(true);
		Location from = mock(Location.class);
		Location to   = mock(Location.class);
		when(from.getX()).thenReturn(0.0);
		when(to.getX()).thenReturn(2.0);
		PlayerMoveEvent move = mock(PlayerMoveEvent.class);
		when(move.getPlayer()).thenReturn(target);
		when(move.getFrom()).thenReturn(from);
		when(move.getTo()).thenReturn(to);
		PlayerCommandPreprocessEvent command = mock(PlayerCommandPreprocessEvent.class);
		when(command.getPlayer()).thenReturn(target);
		when(command.getMessage()).thenReturn("/home");
		PlayerTeleportEvent teleport = mock(PlayerTeleportEvent.class);
		when(teleport.getPlayer()).thenReturn(target);

		listener.onMove(move);
		listener.onCommand(command);
		listener.onTeleport(teleport);

		verify(move).setCancelled(true);
		verify(command).setCancelled(true);
		verify(teleport).setCancelled(true);
	}

	@Test
	@DisplayName("a player outside any window moves, commands and teleports freely")
	void freeOutsideTheWindow() {
		when(windows.isOpen(targetId)).thenReturn(false);
		PlayerCommandPreprocessEvent command = mock(PlayerCommandPreprocessEvent.class);
		when(command.getPlayer()).thenReturn(target);
		PlayerTeleportEvent teleport = mock(PlayerTeleportEvent.class);
		when(teleport.getPlayer()).thenReturn(target);

		listener.onCommand(command);
		listener.onTeleport(teleport);

		verify(command, never()).setCancelled(true);
		verify(teleport, never()).setCancelled(true);
	}

	@Test
	@DisplayName("the target quits: TARGET_QUIT; the hunter quits: HUNTER_QUIT")
	void quitEndsTheWindow() {
		PlayerQuitEvent targetQuit = mock(PlayerQuitEvent.class);
		when(targetQuit.getPlayer()).thenReturn(target);
		PlayerQuitEvent hunterQuit = mock(PlayerQuitEvent.class);
		when(hunterQuit.getPlayer()).thenReturn(hunter);

		listener.onQuit(targetQuit);
		listener.onQuit(hunterQuit);

		verify(windows).close(targetId, CaptureWindows.Exit.TARGET_QUIT);
		verify(windows).closeByHunter(hunterId, CaptureWindows.Exit.HUNTER_QUIT);
	}

	@Test
	@DisplayName("the hunter dies: HUNTER_DIED")
	void hunterDeathEndsTheWindow() {
		PlayerDeathEvent death = mock(PlayerDeathEvent.class);
		when(death.getEntity()).thenReturn(hunter);

		listener.onDeath(death);

		verify(windows).closeByHunter(hunterId, CaptureWindows.Exit.HUNTER_DIED);
	}
}
