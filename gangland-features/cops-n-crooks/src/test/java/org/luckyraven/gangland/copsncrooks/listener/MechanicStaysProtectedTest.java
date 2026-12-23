package org.luckyraven.gangland.copsncrooks.listener;

import net.citizensnpcs.api.CitizensAPI;
import net.citizensnpcs.api.event.NPCSpawnEvent;
import net.citizensnpcs.api.npc.MetadataStore;
import net.citizensnpcs.api.npc.NPC;
import net.citizensnpcs.api.npc.NPCRegistry;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.luckyraven.bartizan.api.event.WeaponRaytraceImpactEvent;
import org.luckyraven.gangland.npc.GanglandNpcMetadata;
import org.luckyraven.keystone.npc.NpcMetadata;
import org.luckyraven.keystone.npc.NpcSupport;
import org.luckyraven.keystone.npc.entity.NpcMarkManager;
import org.luckyraven.keystone.testkit.BukkitStatics;
import org.mockito.MockedStatic;

import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Garages G3: a garage mechanic keeps the protection a trader and a banker keep; any other NPC loses it. */
@DisplayName("The unprotect listeners leave a garage mechanic protected")
class MechanicStaysProtectedTest {

	private final NPC           npc      = mock(NPC.class);
	private final MetadataStore data     = mock(MetadataStore.class);
	private final Player        body     = mock(Player.class);
	private final NPCRegistry   registry = mock(NPCRegistry.class);

	private BukkitStatics             bukkit;
	private MockedStatic<NpcSupport>  support;
	private MockedStatic<CitizensAPI> citizens;

	@BeforeEach
	void setUp() {
		bukkit   = BukkitStatics.install();
		support  = mockStatic(NpcSupport.class);
		citizens = mockStatic(CitizensAPI.class);
		support.when(NpcSupport::available).thenReturn(true);
		citizens.when(CitizensAPI::getNPCRegistry).thenReturn(registry);

		when(npc.data()).thenReturn(data);
		when(npc.getEntity()).thenReturn(body);
		when(npc.isProtected()).thenReturn(true);
		when(registry.isNPC(body)).thenReturn(true);
		when(registry.getNPC(body)).thenReturn(npc);
	}

	@AfterEach
	void tearDown() {
		citizens.close();
		support.close();
		bukkit.close();
	}

	@ParameterizedTest(name = "{0} loses protection {1} time(s)")
	@CsvSource({GanglandNpcMetadata.MECHANIC_ID + ",0", NpcMetadata.BANKER_ID + ",0", "some.other.key,1"})
	void eachPathHonoursTheKey(String key, int stripped) {
		when(data.has(key)).thenReturn(true);
		// a PLAYER NPC without a mark of its own counts as a civilian (GanglandMarkDefaults), as a banker does
		NpcMarkManager marks = mock(NpcMarkManager.class);
		when(marks.getMark(body)).thenReturn("CIVILIAN");
		NpcDamageUnprotectListener damage = new NpcDamageUnprotectListener(marks);

		NPCSpawnEvent spawn = mock(NPCSpawnEvent.class);
		when(spawn.getNPC()).thenReturn(npc);
		new NpcSpawnUnprotectListener(mock(JavaPlugin.class)).onNpcSpawn(spawn);
		verify(npc, stripped == 0 ? never() : times(1)).setProtected(false);

		EntityDamageEvent hit = mock(EntityDamageEvent.class);
		when(hit.getEntity()).thenReturn(body);
		damage.onNpcDamage(hit);
		verify(npc, stripped == 0 ? never() : times(2)).setProtected(false);

		WeaponRaytraceImpactEvent shot = mock(WeaponRaytraceImpactEvent.class);
		when(shot.getHitEntity()).thenReturn(body);
		damage.onWeaponImpact(shot);
		verify(npc, stripped == 0 ? never() : times(3)).setProtected(false);
		if (stripped == 0) verify(body, never()).setInvulnerable(anyBoolean());
	}

}
