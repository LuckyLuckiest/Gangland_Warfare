package org.luckyraven.gangland.copsncrooks.detainment.transport;

import org.bukkit.entity.LivingEntity;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.copsncrooks.npc.police.npc.CopNpc;
import org.luckyraven.gangland.copsncrooks.npc.police.patrol.PatrolFixture;
import org.luckyraven.gangland.copsncrooks.npc.police.state.CopState;
import org.luckyraven.gangland.copsncrooks.station.Station;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** 0.22.0 lane transport: the state of one running leg. */
@DisplayName("TransportLeg - driver, escorts and who is still alive")
class TransportLegTest {

	private PatrolFixture fx;
	private CopNpc        driver;
	private CopNpc        escortA;
	private CopNpc        escortB;
	private TransportLeg  leg;

	@BeforeEach
	void setUp() {
		fx      = new PatrolFixture();
		driver  = fx.cop(CopState.IDLE, 0, 0, fx.at(0, 0));
		escortA = fx.cop(CopState.IDLE, 1, 0, fx.at(0, 0));
		escortB = fx.cop(CopState.IDLE, 2, 0, fx.at(0, 0));
		leg     = new TransportLeg(UUID.randomUUID(), driver, List.of(escortA, escortB), mock(Station.class), 5L);
	}

	@AfterEach
	void tearDown() {
		fx.close();
	}

	@Test
	@DisplayName("cops lists the driver first, then the escorts")
	void cops_driverFirst() {
		assertEquals(List.of(driver, escortA, escortB), leg.cops());
	}

	@Test
	@DisplayName("with everyone alive the driver leads and nobody is wiped")
	void alive_driverLeads() {
		assertSame(driver, leg.lead());
		assertEquals(List.of(driver, escortA, escortB), leg.liveCops());
		assertFalse(leg.wiped());
	}

	@Test
	@DisplayName("a cop whose body is invalid is not live, though nobody marked it dead")
	void invalidCop_notLive() {
		PatrolFixture.kill(driver);

		assertEquals(List.of(escortA, escortB), leg.liveCops());
		assertSame(escortA, leg.lead());
	}

	@Test
	@DisplayName("a cop marked dead is not live even while its body is still valid (the death event fires first)")
	void markedDead_notLive() {
		leg.markDead(escortA);

		assertEquals(List.of(driver, escortB), leg.liveCops());
		leg.markDead(escortA);
		assertEquals(List.of(driver, escortB), leg.liveCops(), "marking twice changes nothing");
	}

	@Test
	@DisplayName("the lead falls to the first live escort when the driver is dead")
	void driverDead_firstLiveEscortLeads() {
		leg.markDead(driver);
		leg.markDead(escortA);

		assertSame(escortB, leg.lead());
		assertFalse(leg.wiped());
	}

	@Test
	@DisplayName("wiped only when the driver and every escort are dead, by mark or by validity")
	void wiped_whenAllDead() {
		leg.markDead(driver);
		leg.markDead(escortA);
		assertFalse(leg.wiped());

		PatrolFixture.kill(escortB);

		assertTrue(leg.wiped());
		assertNull(leg.lead());
		assertTrue(leg.liveCops().isEmpty());
	}

	@Test
	@DisplayName("a lone driver leg is wiped when the driver dies")
	void loneDriver() {
		TransportLeg lone = new TransportLeg(UUID.randomUUID(), driver, List.of(), mock(Station.class), 5L);

		lone.markDead(driver);

		assertTrue(lone.wiped());
	}

	@Test
	@DisplayName("copOf finds a cop by its body, by the body's uuid, and answers null for a stranger or null")
	void copOf_byBody() {
		assertSame(driver, leg.copOf(driver.getEntity()));
		assertSame(escortB, leg.copOf(escortB.getEntity()));
		assertNull(leg.copOf(fx.player(0, 0)));
		assertNull(leg.copOf(null));

		UUID         escortAId = escortA.getEntity().getUniqueId();
		LivingEntity twin      = mock(LivingEntity.class);
		when(twin.getUniqueId()).thenReturn(escortAId);
		assertSame(escortA, leg.copOf(twin), "a different object with the same uuid is the same body");
	}

	@Test
	@DisplayName("a dying cop whose body is already gone still resolves by the uuid recorded at the start")
	void copOf_dyingBodyStillResolved() {
		LivingEntity body = escortA.getEntity();
		UUID         id   = body.getUniqueId();
		TransportLeg late = new TransportLeg(UUID.randomUUID(), driver, List.of(escortA), mock(Station.class), 5L);
		when(escortA.getEntity()).thenReturn(null);

		LivingEntity dying = mock(LivingEntity.class);
		when(dying.getUniqueId()).thenReturn(id);

		assertSame(escortA, late.copOf(dying));
	}

	// ── 0.23.1 P-TRN-1: the pickup flag ─────────────────────────────────

	@Test
	@DisplayName("pickup flag: a new leg is not picking up; beginPickup turns it on, endPickup off")
	void pickupFlag_defaultOff() {
		assertFalse(leg.isPickingUp());

		leg.beginPickup();
		assertTrue(leg.isPickingUp());

		leg.endPickup();
		assertFalse(leg.isPickingUp());
	}

	@Test
	@DisplayName("pickup flag: it lives on the leg, so a second leg stays off and the cops are untouched")
	void pickupFlag_perLeg() {
		TransportLeg other = new TransportLeg(UUID.randomUUID(), driver, List.of(escortA), mock(Station.class), 9L);

		leg.beginPickup();

		assertTrue(leg.isPickingUp());
		assertFalse(other.isPickingUp());
		assertEquals(List.of(driver, escortA, escortB), leg.cops());
		assertSame(driver, leg.lead());
	}

	@Test
	@DisplayName("pickup flag: endPickup without beginPickup is harmless and begin can be repeated")
	void pickupFlag_idempotent() {
		leg.endPickup();
		assertFalse(leg.isPickingUp());

		leg.beginPickup();
		leg.beginPickup();
		assertTrue(leg.isPickingUp());

		leg.endPickup();
		assertFalse(leg.isPickingUp(), "one endPickup closes the phase");
	}
}
