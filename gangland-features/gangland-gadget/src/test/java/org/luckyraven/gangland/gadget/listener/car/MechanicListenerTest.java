package org.luckyraven.gangland.gadget.listener.car;

import net.citizensnpcs.api.event.NPCRightClickEvent;
import net.citizensnpcs.api.event.NPCSpawnEvent;
import net.citizensnpcs.api.npc.MetadataStore;
import net.citizensnpcs.api.npc.NPC;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.data.region.RegionShape;
import org.luckyraven.gangland.gadget.car.garage.Garage;
import org.luckyraven.gangland.gadget.car.garage.GarageMenu;
import org.luckyraven.gangland.gadget.car.garage.GarageRegistry;
import org.luckyraven.gangland.gadget.car.message.GarageMessages;
import org.luckyraven.gangland.npc.GanglandNpcMetadata;

import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** Garages G3: the click on a mechanic, and his body each time Citizens makes a new one. */
@DisplayName("MechanicListener")
class MechanicListenerTest {

	private final GarageRegistry garages  = mock(GarageRegistry.class);
	private final GarageMessages messages = mock(GarageMessages.class);
	private final NPC            npc      = mock(NPC.class);
	private final MetadataStore  data     = mock(MetadataStore.class);
	private final Player         body     = mock(Player.class);
	private final Player         clicker  = mock(Player.class);
	private final Garage         garage   = new Garage(7, "Downtown", "world",
	                                                   RegionShape.Cuboid.of(0, 63, 0, 5, 68, 5), null);

	private MechanicListener listener;

	@BeforeEach
	void setUp() {
		when(npc.data()).thenReturn(data);
		when(npc.getEntity()).thenReturn(body);
		when(messages.parkInside()).thenReturn("park inside");
		when(garages.get(7)).thenReturn(garage);
		listener = new MechanicListener(garages, new GarageMenu(messages));
	}

	private void click() {
		NPCRightClickEvent event = mock(NPCRightClickEvent.class);
		when(event.getNPC()).thenReturn(npc);
		when(event.getClicker()).thenReturn(clicker);
		listener.onRightClick(event);
	}

	private void spawn() {
		NPCSpawnEvent event = mock(NPCSpawnEvent.class);
		when(event.getNPC()).thenReturn(npc);
		listener.onSpawn(event);
	}

	@Test
	@DisplayName("a right click on a mechanic opens his garage")
	void clickOpens() {
		when(data.<Object>get(GanglandNpcMetadata.MECHANIC_ID)).thenReturn(7);

		click();

		verify(clicker).sendMessage("park inside");
	}

	@Test
	@DisplayName("a right click on any other NPC does nothing")
	void otherNpc() {
		click();

		verifyNoInteractions(clicker, garages);
	}

	@Test
	@DisplayName("every body Citizens gives him, also after his chunk was unloaded, takes no damage and does not fall")
	void bodyIsInvulnerable() {
		when(data.has(GanglandNpcMetadata.MECHANIC_ID)).thenReturn(true);

		spawn();

		verify(body).setInvulnerable(true);
		verify(body).setGravity(false);
	}

	@Test
	@DisplayName("the body of another NPC is left alone")
	void otherBody() {
		spawn();

		verify(body, never()).setInvulnerable(anyBoolean());
	}

}
