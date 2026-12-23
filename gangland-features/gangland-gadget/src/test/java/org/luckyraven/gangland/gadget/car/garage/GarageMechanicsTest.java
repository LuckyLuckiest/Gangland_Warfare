package org.luckyraven.gangland.gadget.car.garage;

import net.citizensnpcs.api.npc.MetadataStore;
import net.citizensnpcs.api.npc.NPC;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.EntityType;
import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.gadget.config.GadgetPhysicsConfig;
import org.luckyraven.gangland.npc.GanglandNpcMetadata;
import org.luckyraven.keystone.npc.NpcSupport;
import org.luckyraven.keystone.persistence.repository.IRepository;
import org.luckyraven.keystone.testkit.BukkitStatics;
import org.luckyraven.keystone.testkit.CapturingDiagnostics;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.MockedStatic;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Garages G3: one mechanic per garage with a spot, from start or reload to shutdown. */
@DisplayName("GarageMechanics - the mechanic NPCs")
class GarageMechanicsTest {

	private final JavaPlugin plugin = mock(JavaPlugin.class);
	private final World      world  = mock(World.class);
	private final List<NPC>  made   = new ArrayList<>();

	private BukkitStatics            bukkit;
	private MockedStatic<NpcSupport> citizens;
	private CapturingDiagnostics     diagnostics;
	private GarageRegistry           garages;
	private GarageMechanics          mechanics;

	@SuppressWarnings("unchecked")
	@BeforeEach
	void setUp() {
		bukkit      = BukkitStatics.install();
		citizens    = mockStatic(NpcSupport.class);
		diagnostics = CapturingDiagnostics.install();
		when(world.getName()).thenReturn("world");
		bukkit.statics().when(() -> Bukkit.getWorld("world")).thenReturn(world);
		citizens.when(NpcSupport::available).thenReturn(true);
		citizens.when(() -> NpcSupport.create(any(EntityType.class), anyString())).thenAnswer(invocation -> {
			NPC npc = mock(NPC.class);
			when(npc.data()).thenReturn(mock(MetadataStore.class));
			made.add(npc);
			return Optional.of(npc);
		});

		GadgetPhysicsConfig settings = mock(GadgetPhysicsConfig.class);
		when(settings.getGarageMechanicName()).thenReturn("&6Mechanic");
		garages   = new GarageRegistry(mock(IRepository.class));
		mechanics = new GarageMechanics(plugin, garages, settings);
	}

	@AfterEach
	void tearDown() {
		diagnostics.close();
		citizens.close();
		bukkit.close();
	}

	private Garage garage(String name) {
		return garages.create(name, new Location(world, 0, 64, 0), new Location(world, 5, 64, 5));
	}

	private Garage withSpot(String name) {
		return garages.placeMechanic(garage(name), new Location(world, 1.5, 64, 2.5, 90f, 10f));
	}

	/** Runs the delayed spawn the last start or reload asked for. */
	private void runDelayedSpawn() {
		ArgumentCaptor<Runnable> task = ArgumentCaptor.forClass(Runnable.class);
		verify(bukkit.scheduler(), atLeastOnce()).runTaskLater(eq(plugin), task.capture(), eq(40L));
		task.getValue().run();
	}

	@Test
	@DisplayName("after a start each garage with a spot gets a protected mechanic, marked before he spawns")
	void spawnsAfterStart() {
		garage("Empty");
		Garage downtown = withSpot("Downtown");

		mechanics.onInitialize(true);
		assertTrue(made.isEmpty(), "Citizens is given time first, as for the bankers");
		runDelayedSpawn();
		runDelayedSpawn();

		assertEquals(1, made.size());
		citizens.verify(() -> NpcSupport.create(EntityType.PLAYER, "\u00a76Mechanic"));
		NPC     npc   = made.get(0);
		InOrder order = inOrder(npc, npc.data());
		order.verify(npc.data()).setPersistent(GanglandNpcMetadata.MECHANIC_ID, downtown.id());
		order.verify(npc).setProtected(true);
		order.verify(npc).spawn(new Location(world, 1.5, 64, 2.5, 90f, 0f));
	}

	@Test
	@DisplayName("a reload takes him away and brings him back; a shutdown takes him away")
	void reloadAndShutdown() {
		withSpot("Downtown");
		mechanics.onInitialize(true);
		runDelayedSpawn();

		mechanics.onPreClear();
		verify(made.get(0)).destroy();
		mechanics.onInitialize(false);
		runDelayedSpawn();
		assertEquals(2, made.size());

		mechanics.onShutdown();
		verify(made.get(1)).destroy();
	}

	@Test
	@DisplayName("placing him again moves him, removing the garage removes him")
	void moveAndRemove() {
		Garage garage = withSpot("Downtown");
		assertTrue(mechanics.place(garage));

		assertTrue(mechanics.place(garage));
		assertEquals(2, made.size());
		verify(made.get(0)).destroy();
		verify(made.get(1), never()).destroy();

		mechanics.remove(garage);
		verify(made.get(1)).destroy();
	}

	@Test
	@DisplayName("one mechanic Citizens cannot take away does not keep the others")
	void aFailedRemovalStopsNobodyElse() {
		mechanics.place(withSpot("Downtown"));
		mechanics.place(withSpot("Docks"));
		doThrow(new IllegalStateException("gone")).when(made.get(0)).destroy();

		mechanics.onShutdown();

		verify(made.get(1)).destroy();
	}

	@Test
	@DisplayName("without Citizens nobody is spawned and the console is told once, only when a mechanic is missing")
	void withoutCitizens() {
		citizens.when(NpcSupport::available).thenReturn(false);
		Garage garage = garage("Downtown");
		mechanics.onInitialize(true);
		runDelayedSpawn();
		assertTrue(diagnostics.faults().isEmpty());

		assertFalse(mechanics.place(garages.placeMechanic(garage, new Location(world, 1, 64, 1))));
		runDelayedSpawn();
		runDelayedSpawn();

		assertTrue(made.isEmpty());
		assertEquals(1, diagnostics.faults().size());
	}

}
