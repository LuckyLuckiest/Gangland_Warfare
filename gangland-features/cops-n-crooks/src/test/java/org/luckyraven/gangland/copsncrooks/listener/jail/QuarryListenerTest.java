package org.luckyraven.gangland.copsncrooks.listener.jail;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.block.BlockBreakEvent;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.copsncrooks.detainment.DetainmentService;
import org.luckyraven.gangland.copsncrooks.detainment.intake.JailIntakeService;
import org.luckyraven.gangland.copsncrooks.detainment.inventory.SeizedInventoryService;
import org.luckyraven.gangland.copsncrooks.detainment.paperwork.PaperworkItemFactory;
import org.luckyraven.gangland.copsncrooks.detainment.paperwork.PaperworkView;
import org.luckyraven.gangland.copsncrooks.detainment.transit.TransitService;
import org.luckyraven.gangland.copsncrooks.jail.JailMessages;
import org.luckyraven.gangland.copsncrooks.jail.JailRegistry;
import org.luckyraven.gangland.copsncrooks.jail.JailSettings;
import org.luckyraven.gangland.copsncrooks.jail.JailTestSupport;
import org.luckyraven.gangland.copsncrooks.jail.quarry.QuarryService;
import org.luckyraven.gangland.copsncrooks.jail.quarry.QuarryService.Credit;
import org.luckyraven.gangland.copsncrooks.jail.JailService;
import org.luckyraven.gangland.copsncrooks.listener.police.DetainmentListener;
import org.mockito.ArgumentCaptor;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * P-JAIL-3: a jailed player breaking a quarry material inside his own jail's quarry is cancelled (the block stays, no
 * drop) and credited. Breaking anywhere else stays blocked: this listener leaves such a break alone and
 * {@code DetainmentListener#onBreak} (HIGHEST, ignoreCancelled) cancels it, exactly as in 0.21.8. Real
 * {@link BlockBreakEvent}s are used so that the cancel state is the real one.
 */
@DisplayName("QuarryListener - credit inside the quarry, blocked everywhere else")
class QuarryListenerTest {

	private static final int JAIL_ID = 1;

	private JailTestSupport         support;
	private JailRegistry            jails;
	private DetainmentService       detainment;
	private QuarryService           quarry;
	private JailMessages            messages;
	private JailSettings            settings;
	private Supplier<JailSettings>  settingsSupplier;
	private List<String>            actionBars;
	private QuarryListener          listener;
	private DetainmentListener      detainmentListener;
	private Player                  player;
	private UUID                    playerId;

	@BeforeEach
	void setUp() {
		support = new JailTestSupport();
		support.regions.create("jail-1-quarry", support.at(0, 60, 0), support.at(10, 70, 10), "jail_quarry");
		jails = new JailRegistry();
		jails.setJailLocation(JAIL_ID, support.at(50, 64, 50), 4);
		jails.setJailLocation(2, support.at(80, 64, 80), 4);

		settings         = JailTestSupport.shipped();
		settingsSupplier = () -> settings;

		detainment = mock(DetainmentService.class);
		quarry     = mock(QuarryService.class);
		when(quarry.credit(any(UUID.class))).thenReturn(new Credit(5, 295));
		messages = mock(JailMessages.class);
		when(messages.format(any(JailMessages.Key.class), anyMap())).thenReturn("QUARRY-TEXT");
		actionBars = new ArrayList<>();

		listener = new QuarryListener(detainment, jails, support.volumes, quarry, settingsSupplier, messages,
		                              (p, text) -> actionBars.add(text));
		detainmentListener = new DetainmentListener(detainment, mock(JailService.class), mock(TransitService.class),
		                                            mock(PaperworkItemFactory.class), mock(PaperworkView.class),
		                                            mock(JailIntakeService.class),
		                                  mock(SeizedInventoryService.class));

		playerId = UUID.randomUUID();
		player   = mock(Player.class);
		when(player.getUniqueId()).thenReturn(playerId);
		jails.detainPlayer(JAIL_ID, playerId);
		when(detainment.isJailed(player)).thenReturn(true);
		when(detainment.isRestrained(player)).thenReturn(true);
	}

	private Block block(Material type, Location at) {
		Block block = mock(Block.class);
		when(block.getType()).thenReturn(type);
		when(block.getLocation()).thenReturn(at);
		return block;
	}

	/** The break as the server delivers it: LOW listener first, then the HIGHEST one unless already cancelled. */
	private BlockBreakEvent breakBlock(Block block) {
		BlockBreakEvent event = new BlockBreakEvent(block, player);
		listener.onBreak(event);
		if (!event.isCancelled()) detainmentListener.onBreak(event);
		return event;
	}

	@Test
	@DisplayName("inside the quarry, STONE: cancelled so the block stays, credited, and the action bar shows it")
	void insideQuarryCancelledAndCredited() {
		Block block = block(Material.STONE, support.at(5, 65, 5));

		BlockBreakEvent event = new BlockBreakEvent(block, player);
		listener.onBreak(event);

		assertTrue(event.isCancelled(), "the block must stay");
		verify(quarry).credit(playerId);
		verify(block, never()).setType(any(Material.class));
		assertEquals(List.of("QUARRY-TEXT"), actionBars);
	}

	@Test
	@DisplayName("the action bar text is built from the seconds taken off and the time left")
	void actionBarCarriesSecondsAndRemaining() {
		listener.onBreak(new BlockBreakEvent(block(Material.COBBLESTONE, support.at(5, 65, 5)), player));

		@SuppressWarnings("unchecked") ArgumentCaptor<Map<String, String>> values = ArgumentCaptor.forClass(Map.class);
		verify(messages).format(any(JailMessages.Key.class), values.capture());
		assertEquals("5", values.getValue().get("seconds"));
		assertEquals("295", values.getValue().get("remaining"));
	}

	@Test
	@DisplayName("a paced break is still cancelled (the block stays) but sends no action bar")
	void pacedBreakStillCancelled() {
		when(quarry.credit(playerId)).thenReturn(Credit.NONE);

		BlockBreakEvent event = new BlockBreakEvent(block(Material.STONE, support.at(5, 65, 5)), player);
		listener.onBreak(event);

		assertTrue(event.isCancelled());
		assertTrue(actionBars.isEmpty());
	}

	@Test
	@DisplayName("every listed material counts; a listed material is matched by name")
	void everyListedMaterialCounts() {
		for (Material material : List.of(Material.STONE, Material.COBBLESTONE, Material.ANDESITE, Material.DIORITE,
		                                 Material.GRANITE)) {
			BlockBreakEvent event = new BlockBreakEvent(block(material, support.at(5, 65, 5)), player);
			listener.onBreak(event);
			assertTrue(event.isCancelled(), material.name());
		}
	}

	@Test
	@DisplayName("a jailed player breaking stone outside the quarry stays blocked, with no credit")
	void outsideQuarryStillBlocked() {
		BlockBreakEvent event = breakBlock(block(Material.STONE, support.at(500, 65, 5)));

		assertTrue(event.isCancelled(), "DetainmentListener keeps it blocked");
		verify(quarry, never()).credit(any(UUID.class));
		assertTrue(actionBars.isEmpty());
	}

	@Test
	@DisplayName("inside the quarry but not a quarry material (DIRT): blocked, no credit")
	void wrongMaterialInsideQuarryStillBlocked() {
		BlockBreakEvent event = breakBlock(block(Material.DIRT, support.at(5, 65, 5)));

		assertTrue(event.isCancelled());
		verify(quarry, never()).credit(any(UUID.class));
	}

	@Test
	@DisplayName("a quarry of another jail does not count")
	void otherJailsQuarryDoesNotCount() {
		support.regions.create("jail-2-quarry", support.at(200, 60, 200), support.at(210, 70, 210), "jail_quarry");

		BlockBreakEvent event = breakBlock(block(Material.STONE, support.at(205, 65, 205)));

		assertTrue(event.isCancelled(), "blocked by DetainmentListener");
		verify(quarry, never()).credit(any(UUID.class));
	}

	@Test
	@DisplayName("a free player mining in the quarry is left alone")
	void freePlayerLeftAlone() {
		when(detainment.isJailed(player)).thenReturn(false);
		when(detainment.isRestrained(player)).thenReturn(false);

		BlockBreakEvent event = breakBlock(block(Material.STONE, support.at(5, 65, 5)));

		assertFalse(event.isCancelled());
		verify(quarry, never()).credit(any(UUID.class));
	}

	@Test
	@DisplayName("a handcuffed (not yet jailed) player in the quarry is blocked, with no credit")
	void handcuffedPlayerEarnsNothing() {
		when(detainment.isJailed(player)).thenReturn(false);

		BlockBreakEvent event = breakBlock(block(Material.STONE, support.at(5, 65, 5)));

		assertTrue(event.isCancelled());
		verify(quarry, never()).credit(any(UUID.class));
	}

	@Test
	@DisplayName("a jailed player the jail registry has no cell for earns nothing")
	void noCellEarnsNothing() {
		jails.releasePlayer(playerId);

		BlockBreakEvent event = breakBlock(block(Material.STONE, support.at(5, 65, 5)));

		assertTrue(event.isCancelled(), "still blocked");
		verify(quarry, never()).credit(any(UUID.class));
	}

	@Test
	@DisplayName("Quarry.Enabled false and the master switch off: the break stays blocked, no credit")
	void disabledQuarryEarnsNothing() {
		settings = new JailSettings(true, false, new JailSettings.Quarry(false, 5, 0.5, 1000L, List.of("STONE")),
		                            settings.commissary(), settings.yard());
		assertTrue(breakBlock(block(Material.STONE, support.at(5, 65, 5))).isCancelled());

		settings = new JailSettings(false, false, JailTestSupport.shipped().quarry(), settings.commissary(),
		                            settings.yard());
		assertTrue(breakBlock(block(Material.STONE, support.at(5, 65, 5))).isCancelled());

		verify(quarry, never()).credit(any(UUID.class));
	}

	@Test
	@DisplayName("a block whose location has no world is outside every volume")
	void nullWorldBlockIsOutside() {
		BlockBreakEvent event = breakBlock(block(Material.STONE, new Location(null, 5, 65, 5)));

		assertTrue(event.isCancelled());
		verify(quarry, never()).credit(any(UUID.class));
	}

	@Test
	@DisplayName("a jailed inmate quitting keeps his quarry ledger, so a relog cannot grant a fresh Max_Share")
	void jailedQuitKeepsTheLedger() {
		listener.onQuit(new org.bukkit.event.player.PlayerQuitEvent(player, "bye"));

		verify(quarry, never()).forget(any(UUID.class));
	}

	@Test
	@DisplayName("M4: a released player quitting has his quarry allowance forgotten, so the ledger map cannot grow")
	void releasedQuitForgetsTheLedger() {
		when(detainment.isJailed(player)).thenReturn(false);

		listener.onQuit(new org.bukkit.event.player.PlayerQuitEvent(player, "bye"));

		verify(quarry).forget(playerId);
	}
}
