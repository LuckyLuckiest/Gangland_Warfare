package org.luckyraven.gangland.copsncrooks.npc.police.k9;

import com.cryptomorin.xseries.XAttribute;
import net.citizensnpcs.api.ai.NavigatorParameters;
import net.citizensnpcs.api.npc.NPC;
import net.citizensnpcs.trait.WolfModifiers;
import org.bukkit.DyeColor;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.Player;
import org.bukkit.entity.Wolf;
import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.civilians.npc.entity.EntityMark;
import org.luckyraven.gangland.copsncrooks.npc.police.config.CopConfigProvider;
import org.luckyraven.gangland.copsncrooks.npc.police.config.K9Settings;
import org.luckyraven.keystone.npc.entity.NpcMarkManager;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * P-K9-1/2/9 on the real {@link K9Dog} (r1 B2): a mocked NPC and wolf in reach of a mocked target, in the style of
 * {@code CopNpcFieldCareTest}. AI tick rate 10: each {@code tick()} takes 10 server ticks off the bite cooldown.
 */
@DisplayName("K9Dog - wolf body: bite cooldown needs tick(), police mark and health, wolf traits")
class K9DogTest {

	private World               world;
	private NPC                 npc;
	private Wolf                wolf;
	private Player              target;
	private WolfModifiers       wolfTraits;
	private NavigatorParameters defaults;
	private NavigatorParameters local;
	private NpcMarkManager      marks;
	private AttributeInstance   maxHealth;
	private K9Settings          settings;
	private K9Dog               dog;

	@BeforeEach
	void setUp() {
		world      = mock(World.class);
		npc        = mock(NPC.class, org.mockito.Mockito.RETURNS_DEEP_STUBS);
		wolf       = mock(Wolf.class);
		target     = mock(Player.class);
		wolfTraits = mock(WolfModifiers.class);
		defaults   = mock(NavigatorParameters.class);
		local      = mock(NavigatorParameters.class);
		marks      = mock(NpcMarkManager.class);
		maxHealth  = mock(AttributeInstance.class);
		settings   = new K9Settings(true, 2, 30.0, 1.35, 4.0, 24.0, 6.0, 60, 5, 40, 20, 32.0);

		when(npc.getNavigator().getDefaultParameters()).thenReturn(defaults);
		when(npc.getNavigator().getLocalParameters()).thenReturn(local);
		doReturn(wolfTraits).when(npc).getOrAddTrait(WolfModifiers.class);
		when(npc.isSpawned()).thenReturn(true);
		when(npc.isProtected()).thenReturn(false);
		when(npc.getEntity()).thenReturn(wolf);
		when(wolf.isDead()).thenReturn(false);
		when(wolf.isInvulnerable()).thenReturn(false);
		when(wolf.getWorld()).thenReturn(world);
		when(wolf.getLocation()).thenAnswer(inv -> new Location(world, 0, 64, 0));
		when(wolf.hasLineOfSight(target)).thenReturn(true);
		when(wolf.getAttribute(XAttribute.MAX_HEALTH.get())).thenReturn(maxHealth);
		when(target.isDead()).thenReturn(false);
		when(target.getWorld()).thenReturn(world);
		when(target.getLocation()).thenAnswer(inv -> new Location(world, 1.5, 64, 0));
		when(target.getEyeLocation()).thenAnswer(inv -> new Location(world, 1.5, 65.6, 0));

		CopConfigProvider nav = mock(CopConfigProvider.class);
		when(nav.getAiTickRate()).thenReturn(10);
		dog = new K9Dog(mock(JavaPlugin.class), npc, new Location(world, 0, 64, 0), nav, settings, marks);
	}

	@Test
	@DisplayName("P-K9-2 past the NORMAL reaction delay one swing; no second swing until tick() has run the 20-tick bite cooldown down (red without tick())")
	void biteCooldown_needsTick() {
		dog.attackEntity(target);
		verify(wolf, never()).swingMainHand();

		dog.tick();
		dog.tick();
		dog.attackEntity(target);
		verify(wolf, times(1)).swingMainHand();

		dog.attackEntity(target);
		verify(wolf, times(1)).swingMainHand();

		dog.tick();
		dog.attackEntity(target);
		verify(wolf, times(1)).swingMainHand();

		dog.tick();
		dog.attackEntity(target);
		verify(wolf, times(2)).swingMainHand();
	}

	@Test
	@DisplayName("P-K9-2 setMeleeProfile(BITE): a target 2.5 blocks away is beyond the wolf's reach of 2.0, so no swing (the default reach of 3.0 would swing)")
	void bite_beyondReachNoSwing() {
		when(target.getLocation()).thenAnswer(inv -> new Location(world, 2.5, 64, 0));

		dog.attackEntity(target);
		dog.tick();
		dog.tick();
		dog.attackEntity(target);

		verify(wolf, never()).swingMainHand();
	}

	@Test
	@DisplayName("P-K9-2 BITE is the wolf bite (reach 2.0, approach 1.2, 20 ticks) and biteReach() answers its reach")
	void bite_profile() {
		assertEquals(2.0, K9Dog.BITE.reach());
		assertEquals(1.2, K9Dog.BITE.approach());
		assertEquals(20, K9Dog.BITE.cooldownTicks());
		assertEquals(2.0, dog.biteReach());
	}

	@Test
	@DisplayName("P-K9-2 the dog never uses a ranged attack and bites for Bite_Damage")
	void meleeOnly_biteDamage() {
		assertFalse(dog.isRangedAttacker());
		assertEquals(4.0, dog.getAttackDamage());
	}

	@Test
	@DisplayName("P-K9-9 equip sets the POLICE mark and max health = settings.health on the wolf")
	void equip_policeMarkAndHealth() {
		clearInvocations(marks, wolf, maxHealth);

		dog.equip();

		verify(marks).setMark(wolf, EntityMark.POLICE.name());
		verify(maxHealth).setBaseValue(30.0);
		verify(wolf).setHealth(30.0);
	}

	@Test
	@DisplayName("the wolf is tamed with a BLUE collar, not sitting, and walks at Speed on both parameter sets")
	void wolfTraits_andSpeed() {
		verify(wolfTraits).setTamed(true);
		verify(wolfTraits).setCollarColor(DyeColor.BLUE);
		verify(wolfTraits).setSitting(false);
		verify(defaults).speedModifier(1.35f);
		verify(local).speedModifier(1.35f);
	}

	@Test
	@DisplayName("setAngry goes through the Citizens WolfModifiers trait")
	void setAngry_usesWolfModifiers() {
		dog.setAngry(true);
		verify(wolfTraits).setAngry(true);

		dog.setAngry(false);
		verify(wolfTraits).setAngry(false);
	}

	@Test
	@DisplayName("P-K9-9 refreshBody equips a body once and again only after Citizens swapped the entity")
	void refreshBody_reappliesOnEntitySwap() {
		dog.refreshBody();
		dog.refreshBody();
		verify(marks, times(1)).setMark(wolf, EntityMark.POLICE.name());
		verify(maxHealth, times(1)).setBaseValue(30.0);

		Wolf replacement = mock(Wolf.class);
		when(replacement.getAttribute(XAttribute.MAX_HEALTH.get())).thenReturn(mock(AttributeInstance.class));
		when(npc.getEntity()).thenReturn(replacement);

		dog.refreshBody();
		dog.refreshBody();
		verify(marks, times(1)).setMark(replacement, EntityMark.POLICE.name());
		verify(marks, times(1)).setMark(wolf, EntityMark.POLICE.name());
	}
}
