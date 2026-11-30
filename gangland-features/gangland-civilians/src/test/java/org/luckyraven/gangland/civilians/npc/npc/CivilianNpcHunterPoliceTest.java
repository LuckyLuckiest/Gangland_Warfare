package org.luckyraven.gangland.civilians.npc.npc;

import net.citizensnpcs.api.npc.NPC;
import org.bukkit.entity.EntityType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.civilians.npc.CivilianState;
import org.luckyraven.gangland.civilians.npc.config.CivilianDropConfig;
import org.luckyraven.gangland.civilians.npc.config.CivilianTypeConfig;
import org.luckyraven.gangland.civilians.npc.config.CivilianWearableConfig;

import java.lang.reflect.Field;
import java.util.HashMap;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.withSettings;

/**
 * 0.22.0 P-HUNT-3 "cops ignore hunters": a hostile civilian entering COMBAT is flagged wanted-by-police
 * ({@code CivilianNpc.transitionTo}) and {@code CopManager:1672} then hunts every flagged one. A bounty hunter fights
 * the mark, so it must never carry that flag; a gang member keeps it (the control).
 */
@DisplayName("CivilianNpc.transitionTo - bounty hunters are never wanted by police (P-HUNT-3)")
class CivilianNpcHunterPoliceTest {

	@Test
	@DisplayName("a bounty_hunter in COMBAT stays !isWantedByPolice")
	void hunterInCombatIsNotWantedByPolice() throws Exception {
		CivilianNpc hunter = npc("bounty_hunter");

		hunter.transitionTo(CivilianState.COMBAT);

		assertEquals(CivilianState.COMBAT, hunter.getCurrentState());
		assertFalse(hunter.isWantedByPolice(), "cops would shoot the posse that is hunting the mark");
	}

	@Test
	@DisplayName("control: a gang_member entering COMBAT is wanted by police, and leaving COMBAT clears it")
	void gangMemberInCombatIsStillWanted() throws Exception {
		CivilianNpc gangster = npc("gang_member");

		gangster.transitionTo(CivilianState.COMBAT);
		assertTrue(gangster.isWantedByPolice());

		gangster.transitionTo(CivilianState.IDLE);
		assertFalse(gangster.isWantedByPolice());
	}

	/** A CivilianNpc whose real methods run without the Citizens/AbstractNpc constructor; only the fields used are wired. */
	private static CivilianNpc npc(String faction) throws Exception {
		CivilianNpc npc = mock(CivilianNpc.class, withSettings().defaultAnswer(CALLS_REAL_METHODS));
		set(CivilianNpc.class, npc, "typeConfig",
		    new CivilianTypeConfig(faction, faction, EntityType.PLAYER, 30.0, true,
		                           new CivilianWearableConfig("", "", "", ""), List.of(), List.of(), List.of(),
		                           new CivilianDropConfig(List.of(), 0.0), null, faction));
		set(CivilianNpc.class, npc, "behaviors", new HashMap<CivilianState, Object>());
		set(CivilianNpc.class, npc, "currentState", CivilianState.IDLE);
		set(org.luckyraven.keystone.npc.AbstractNpc.class, npc, "npc", mock(NPC.class));
		return npc;
	}

	private static void set(Class<?> owner, Object target, String name, Object value) throws Exception {
		Field field = owner.getDeclaredField(name);
		field.setAccessible(true);
		field.set(target, value);
	}
}
