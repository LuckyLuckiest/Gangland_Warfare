package org.luckyraven.gangland.copsncrooks.npc.police.mounted;

import net.citizensnpcs.api.ai.NavigatorParameters;
import net.citizensnpcs.api.npc.NPC;
import net.citizensnpcs.trait.HorseModifiers;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.copsncrooks.npc.police.config.CopConfigProvider;
import org.luckyraven.gangland.copsncrooks.npc.police.config.MountedSettings;
import org.mockito.ArgumentCaptor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** The police horse body: saddle and speed from the settings, no melee, no ranged, never saved (D-23-06, P-BODY-3). */
@DisplayName("CopHorse - saddled Citizens horse, Cops.Mounted.Speed, never saved")
class CopHorseTest {

	private NPC                 npc;
	private HorseModifiers      traits;
	private NavigatorParameters defaults;
	private NavigatorParameters local;
	private CopHorse            horse;

	@BeforeEach
	void setUp() {
		npc      = mock(NPC.class, org.mockito.Mockito.RETURNS_DEEP_STUBS);
		traits   = mock(HorseModifiers.class);
		defaults = mock(NavigatorParameters.class);
		local    = mock(NavigatorParameters.class);
		when(npc.getNavigator().getDefaultParameters()).thenReturn(defaults);
		when(npc.getNavigator().getLocalParameters()).thenReturn(local);
		doReturn(traits).when(npc).getOrAddTrait(HorseModifiers.class);
		horse = new CopHorse(mock(JavaPlugin.class), npc, new Location(mock(World.class), 0, 64, 0),
		                     mock(CopConfigProvider.class), new MountedSettings(true, 2, 1.6, 0.25, 120, 24.0));
	}

	@Test
	@DisplayName("the navigator speed modifier is Cops.Mounted.Speed on both parameter sets")
	void speedFromSettings() {
		verify(defaults).speedModifier(1.6f);
		verify(local).speedModifier(1.6f);
	}

	@Test
	@DisplayName("the horse is saddled once through the HorseModifiers trait, with a real saddle")
	void saddled() {
		ArgumentCaptor<ItemStack> saddle = ArgumentCaptor.forClass(ItemStack.class);
		verify(traits, times(1)).setSaddle(saddle.capture());
		assertEquals(Material.SADDLE, saddle.getValue().getType());
	}

	@Test
	@DisplayName("it never shoots and never bites (no ranged attack, no damage) and is never saved (no SHOULD_SAVE true)")
	void neverAttacks() {
		assertFalse(horse.canUseRangedAttack());
		assertEquals(0.0, horse.getAttackDamage());
		// any(Class) matcher: naming NPC.Metadata.SHOULD_SAVE would run Metadata.<clinit>, which needs a shaded lib the test classpath lacks
		verify(npc.data(), org.mockito.Mockito.never()).setPersistent(org.mockito.ArgumentMatchers.any(NPC.Metadata.class), org.mockito.ArgumentMatchers.eq(true));
	}

	@Test
	@DisplayName("isValid never strips Citizens protection or invulnerability (D-23-06): the horse stays unkillable")
	void isValid_keepsProtection() {
		org.bukkit.entity.LivingEntity body = mock(org.bukkit.entity.LivingEntity.class);
		when(npc.isSpawned()).thenReturn(true);
		when(npc.isProtected()).thenReturn(true);
		doReturn(body).when(npc).getEntity();
		when(body.isDead()).thenReturn(false);
		when(body.isInvulnerable()).thenReturn(true);
		org.junit.jupiter.api.Assertions.assertTrue(horse.isValid());
		verify(npc, org.mockito.Mockito.never()).setProtected(false);
		verify(body, org.mockito.Mockito.never()).setInvulnerable(false);
	}

}
