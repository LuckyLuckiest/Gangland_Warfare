package org.luckyraven.gangland.copsncrooks.npc.police.npc;

import net.citizensnpcs.api.npc.NPC;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.copsncrooks.npc.police.config.CopConfigProvider;
import org.luckyraven.gangland.copsncrooks.npc.police.config.CopTierConfig;
import org.luckyraven.gangland.npc.TacticsConfig;
import org.luckyraven.keystone.npc.AbstractNpc;
import org.luckyraven.keystone.npc.NpcDifficulty;

import java.lang.reflect.Field;
import java.util.List;
import java.util.Map;
import java.util.function.LongSupplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.mock;

/**
 * D-23-25 C: a cop seated on a police horse is never unreachable and never hopeless (his own navigator is paused, the
 * horse walks), so {@code Cops.Stuck}, the 0.21 standoff trigger and overwatch never see him as stuck. One flag, two
 * overrides; unseated, he reports Keystone's own values.
 */
@DisplayName("CopNpc - mounted flag: never unreachable, never hopeless while seated")
class CopNpcMountedTest {

	@Test
	@DisplayName("mounted_neverUnreachable: seated -> millisUnreachable() 0 and isNavigationHopeless() false; unseated -> the stale values again")
	void mounted_neverUnreachable() throws Exception {
		CopNpc cop = cop();
		assertFalse(cop.isMounted());
		makeStale(cop, 60_000L);
		assertTrue(cop.millisUnreachable() >= 59_000L, "control: unseated he is unreachable " + cop.millisUnreachable());
		assertTrue(cop.isNavigationHopeless(), "control: unseated he is hopeless");

		cop.setMounted(true);
		assertTrue(cop.isMounted());
		assertEquals(0L, cop.millisUnreachable());
		assertFalse(cop.isNavigationHopeless());

		cop.setMounted(false);
		assertFalse(cop.isMounted());
		assertTrue(cop.millisUnreachable() >= 59_000L, "back on foot, the stale reading shows again");
		assertTrue(cop.isNavigationHopeless());
	}

	private static CopNpc cop() {
		return new CopNpc(mock(JavaPlugin.class), mock(NPC.class, RETURNS_DEEP_STUBS), tier(), Map.of(),
		                  new Location(mock(World.class), 0, 64, 0), mock(CopConfigProvider.class));
	}

	/** Makes Keystone's own bookkeeping say: unreachable for {@code ms} and no route (private fields, read by the two getters). */
	private static void makeStale(CopNpc cop, long ms) throws Exception {
		Object navigation = field(AbstractNpc.class, "navigation").get(cop);
		field(navigation.getClass(), "navigationHopeless").setBoolean(navigation, true);
		Object pursuit = field(AbstractNpc.class, "pursuit").get(cop);
		LongSupplier clock = (LongSupplier) field(pursuit.getClass(), "clock").get(pursuit);
		field(pursuit.getClass(), "unreachableSince").setLong(pursuit, clock.getAsLong() - ms);
	}

	private static Field field(Class<?> owner, String name) throws Exception {
		Field field = owner.getDeclaredField(name);
		field.setAccessible(true);
		return field;
	}

	private static CopTierConfig tier() {
		return new CopTierConfig(1, "&9Officer", 40.0, 2.0, 1.2, 2.0, false, false, List.of(), List.of(), null, null,
		                         null, null, NpcDifficulty.EASY, TacticsConfig.DEFAULT, 0.25);
	}
}
