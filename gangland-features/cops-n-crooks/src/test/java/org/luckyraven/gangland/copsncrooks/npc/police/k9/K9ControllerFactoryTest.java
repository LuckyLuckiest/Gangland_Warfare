package org.luckyraven.gangland.copsncrooks.npc.police.k9;

import net.citizensnpcs.api.npc.MetadataStore;
import net.citizensnpcs.api.npc.NPC;
import org.bukkit.Location;
import org.bukkit.entity.EntityType;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.keystone.npc.NpcSupport;
import org.mockito.MockedStatic;

import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 0.23.0 k9-bind: the public {@link K9Controller} constructor (DESIGN 2.3) builds the dog body with
 * {@code NpcSupport.create(EntityType.WOLF, "K9")} and nothing else: spawning belongs to the controller (D-23-28),
 * transience to {@code NpcSupport.create} (P-BODY-3), a missing Citizens to the controller's "no wolf body" latch
 * (P-K9-10). Driven through one AI tick of the {@link K9Fixture} chase; the dog is never built (spawn stays false), so
 * the real K9Dog is not needed here.
 */
@DisplayName("K9Controller - the public constructor and its wolf factory")
class K9ControllerFactoryTest {

	private K9Fixture                fx;
	private K9Controller             controller;
	private MockedStatic<NpcSupport> npcs;

	@BeforeEach
	void setUp() {
		fx         = new K9Fixture();
		controller = new K9Controller(fx.plugin, () -> fx.provider, fx.copManager, fx.spawns, fx.radio, fx.marks,
		                              fx.downed, p -> fx.level.get(), fx.clock::get);
		npcs       = org.mockito.Mockito.mockStatic(NpcSupport.class);
	}

	@AfterEach
	void tearDown() {
		npcs.close();
	}

	private void tick() {
		controller.tick(fx.target, fx.group);
	}

	/** A created NPC whose spawn fails, with a metadata store the persistence test can watch. */
	private NPC created(MetadataStore store, AtomicBoolean spawnedWhenCreated) {
		NPC npc = fx.newNpc(false);
		when(npc.data()).thenReturn(store);
		npcs.when(() -> NpcSupport.create(EntityType.WOLF, "K9")).thenAnswer(inv -> {
			spawnedWhenCreated.set(npc.isSpawned());
			return Optional.of(npc);
		});
		return npc;
	}

	@Test
	@DisplayName("publicCtor_usesNpcSupportWolf: the spawn path calls NpcSupport.create(EntityType.WOLF, \"K9\")")
	void publicCtor_usesNpcSupportWolf() {
		created(mock(MetadataStore.class), new AtomicBoolean());

		tick();

		npcs.verify(() -> NpcSupport.create(EntityType.WOLF, "K9"), times(1));
	}

	@Test
	@DisplayName("citizensAbsent_noDogNoThrow: NpcSupport.create empty -> no unit, no exception, one warning however often he ticks (P-K9-10)")
	void citizensAbsent_noDogNoThrow() {
		npcs.when(() -> NpcSupport.create(any(EntityType.class), any(String.class))).thenReturn(Optional.empty());
		try (K9Log log = new K9Log()) {
			assertDoesNotThrow(() -> {
				tick();
				tick();
			});

			assertEquals(1, log.warnings.size(), log.warnings.toString());
		}
		assertFalse(controller.isActive(fx.targetId));
		assertNull(controller.unitFor(fx.targetId));
		npcs.verify(() -> NpcSupport.create(EntityType.WOLF, "K9"), times(1));
	}

	@Test
	@DisplayName("factoryCreatesOnly_neverSpawns: the factory hands back an unspawned NPC; the controller spawns it exactly once")
	void factoryCreatesOnly_neverSpawns() {
		AtomicBoolean spawnedWhenCreated = new AtomicBoolean(true);
		NPC           npc                = created(mock(MetadataStore.class), spawnedWhenCreated);

		tick();

		npcs.verify(() -> NpcSupport.create(EntityType.WOLF, "K9"), times(1));
		assertFalse(spawnedWhenCreated.get());
		verify(npc, times(1)).spawn(any(Location.class));
	}

	@Test
	@DisplayName("spawnFalse_endToEnd_noUnitNoThrow: a created NPC that will not spawn -> destroy(), no unit, no exception, K9 still on (A7)")
	void spawnFalse_endToEnd_noUnitNoThrow() {
		NPC npc = created(mock(MetadataStore.class), new AtomicBoolean());

		assertDoesNotThrow(this::tick);

		npcs.verify(() -> NpcSupport.create(EntityType.WOLF, "K9"), times(1));
		verify(npc).destroy();
		assertFalse(controller.isActive(fx.targetId));
		fx.clock.addAndGet(5_001L);
		tick();
		npcs.verify(() -> NpcSupport.create(EntityType.WOLF, "K9"), times(2));
	}

	@Test
	@DisplayName("neverPersisted: no setPersistent(SHOULD_SAVE, true) on the created NPC on any path (P-BODY-3)")
	void neverPersisted() {
		MetadataStore store = mock(MetadataStore.class);
		created(store, new AtomicBoolean());

		tick();

		npcs.verify(() -> NpcSupport.create(EntityType.WOLF, "K9"), times(1));
		// any(Class) matcher: naming NPC.Metadata.SHOULD_SAVE would run Metadata.<clinit>, which needs a shaded lib the test classpath lacks
		verify(store, never()).setPersistent(any(NPC.Metadata.class), eq(true));
	}
}
