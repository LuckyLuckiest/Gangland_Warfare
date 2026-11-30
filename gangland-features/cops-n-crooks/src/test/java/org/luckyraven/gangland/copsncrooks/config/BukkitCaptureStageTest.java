package org.luckyraven.gangland.copsncrooks.config;

import org.bukkit.Bukkit;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.copsncrooks.detainment.DetainmentService;
import org.luckyraven.gangland.copsncrooks.hunter.license.CaptureWindows;
import org.luckyraven.gangland.core.downed.DownedPlayerRegistry;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** 0.22.0 gate-fix r1: the Bukkit side of the capture window, the postponed death. */
class BukkitCaptureStageTest {

	private final DetainmentService detainment = mock(DetainmentService.class);
	private final Player            target     = mock(Player.class);
	private final Player            killer     = mock(Player.class);
	private final UUID              targetId   = UUID.randomUUID();
	private final UUID              hunterId   = UUID.randomUUID();

	private CopsNCrooksModuleConfig.BukkitCaptureStage stage() {
		when(target.getUniqueId()).thenReturn(targetId);
		return new CopsNCrooksModuleConfig.BukkitCaptureStage(detainment);
	}

	@Test
	@DisplayName("the postponed death deals lethal but modest damage: core createBloodParticle scales particles with it (T-1043 gate r1)")
	void killDamageIsAtMost1000() {
		CopsNCrooksModuleConfig.BukkitCaptureStage stage = stage();

		try (MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class)) {
			bukkit.when(() -> Bukkit.getPlayer(hunterId)).thenReturn(killer);

			stage.kill(target, hunterId, CaptureWindows.Exit.TIMEOUT);
		}

		ArgumentCaptor<Double> amount = ArgumentCaptor.forClass(Double.class);
		verify(target).damage(amount.capture(), eq((Entity) killer));
		assertTrue(amount.getValue() <= 1000.0, "damage " + amount.getValue() + " would send millions of particles");
		assertTrue(amount.getValue() >= 100.0, "still lethal through the 96% armour cap: " + amount.getValue());
	}

	/** Runs the postponed death with the hunter online; the core's reaction to the damage is {@code onDamage}. */
	private void kill(CaptureWindows.Exit exit, Runnable onDamage) {
		CopsNCrooksModuleConfig.BukkitCaptureStage stage = stage();
		org.mockito.Mockito.doAnswer(invocation -> {
			onDamage.run();
			return null;
		}).when(target).damage(anyDouble(), org.mockito.ArgumentMatchers.any(Entity.class));

		try (MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class)) {
			bukkit.when(() -> Bukkit.getPlayer(hunterId)).thenReturn(killer);

			stage.kill(target, hunterId, exit);
		}
	}

	@Test
	@DisplayName("the core downed him on the damage (Respawn on): no setHealth(0), he is not left dead and downed")
	void coreDownedHimSoNoSetHealth() {
		kill(CaptureWindows.Exit.TIMEOUT, () -> DownedPlayerRegistry.add(targetId));
		DownedPlayerRegistry.remove(targetId);

		verify(target, never()).setHealth(0.0);
	}

	@Test
	@DisplayName("the core busted him on the damage (cuffed): no setHealth(0), a restrained player is not killed")
	void coreBustedHimSoNoSetHealth() {
		when(detainment.isRestrained(target)).thenReturn(true);

		kill(CaptureWindows.Exit.TIMEOUT, () -> { });

		verify(target, never()).setHealth(0.0);
	}

	@Test
	@DisplayName("a totem or a cancelled hit left him alive and free: the death is owed, setHealth(0)")
	void aliveAndFreeIsKilled() {
		kill(CaptureWindows.Exit.TIMEOUT, () -> { });

		verify(target).setHealth(0.0);
	}

	@Test
	@DisplayName("TARGET_QUIT death is credited to the hunter: setHealth(0) straight away, then the registry entry is removed (the core may have re-added it)")
	void targetQuitDiesAndLeavesTheRegistry() {
		org.mockito.Mockito.doAnswer(invocation -> {
			DownedPlayerRegistry.add(targetId);
			return null;
		}).when(target).setHealth(0.0);

		CopsNCrooksModuleConfig.BukkitCaptureStage stage = stage();
		try (MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class)) {
			bukkit.when(() -> Bukkit.getPlayer(hunterId)).thenReturn(killer);

			stage.kill(target, hunterId, CaptureWindows.Exit.TARGET_QUIT);
		}

		verify(target).setHealth(0.0);
		assertFalse(DownedPlayerRegistry.isDowned(targetId), "a quitter leaves no registry entry behind");
	}

	@Test
	@DisplayName("TARGET_QUIT: the credited damage hit lands first (kill claim for the hunter), then setHealth(0) (C-72.4/.6)")
	void targetQuitIsCreditedToTheHunter() {
		CopsNCrooksModuleConfig.BukkitCaptureStage stage = stage();
		try (MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class)) {
			bukkit.when(() -> Bukkit.getPlayer(hunterId)).thenReturn(killer);

			stage.kill(target, hunterId, CaptureWindows.Exit.TARGET_QUIT);
		}

		org.mockito.InOrder order = org.mockito.Mockito.inOrder(target);
		order.verify(target).damage(anyDouble(), eq((Entity) killer));
		order.verify(target).setHealth(0.0);
		assertFalse(DownedPlayerRegistry.isDowned(targetId));
	}
}
