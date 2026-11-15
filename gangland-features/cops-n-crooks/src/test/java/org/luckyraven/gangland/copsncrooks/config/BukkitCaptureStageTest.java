package org.luckyraven.gangland.copsncrooks.config;

import org.bukkit.Bukkit;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.copsncrooks.detainment.DetainmentService;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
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

			stage.kill(target, hunterId);
		}

		ArgumentCaptor<Double> amount = ArgumentCaptor.forClass(Double.class);
		verify(target).damage(amount.capture(), eq((Entity) killer));
		assertTrue(amount.getValue() <= 1000.0, "damage " + amount.getValue() + " would send millions of particles");
		assertTrue(amount.getValue() >= 100.0, "still lethal through the 96% armour cap: " + amount.getValue());
	}
}
