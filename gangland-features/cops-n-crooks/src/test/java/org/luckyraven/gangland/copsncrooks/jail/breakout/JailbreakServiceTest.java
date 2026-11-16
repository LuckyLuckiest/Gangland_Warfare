package org.luckyraven.gangland.copsncrooks.jail.breakout;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.copsncrooks.jail.JailRegistry;
import org.luckyraven.gangland.copsncrooks.jail.JailSettings;
import org.luckyraven.gangland.copsncrooks.jail.JailTestSupport;
import org.luckyraven.gangland.copsncrooks.jail.breakout.JailbreakService.Outcome;
import org.luckyraven.gangland.copsncrooks.jail.breakout.JailbreakService.Result;
import org.luckyraven.gangland.item.unique.UniqueItemUtil;
import org.mockito.MockedStatic;

import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

/**
 * P-JBRK-2 / P-JBRK-3: the hold (8 s, no move over one block, cancel after a 1 s gap) with an injected clock, and the
 * two questions the listeners ask: is this the loose wall of my own cell block, and may I pick this item up.
 */
@DisplayName("JailbreakService - hold, cancel, wall and smuggle rules")
class JailbreakServiceTest {

	private static final int JAIL_ID = 1;

	private JailTestSupport        support;
	private JailRegistry           jails;
	private JailSettings           settings;
	private Supplier<JailSettings> settingsSupplier;
	private AtomicLong             clock;
	private JailbreakService       service;
	private UUID                   inmate;
	private Player                 inmatePlayer;
	private Location               wall;
	private Location               standing;
	private MockedStatic<UniqueItemUtil> util;

	@BeforeEach
	void setUp() {
		support = new JailTestSupport();
		support.regions.create("jail-1-cells", support.at(0, 60, 0), support.at(10, 70, 10), "jail_cells");
		support.regions.create("jail-2-cells", support.at(100, 60, 100), support.at(110, 70, 110), "jail_cells");
		jails = new JailRegistry();
		jails.setJailLocation(JAIL_ID, support.at(5, 64, 5), 4);
		jails.setJailLocation(2, support.at(105, 64, 105), 4);

		settings         = JailTestSupport.shipped();
		settingsSupplier = () -> settings;
		clock            = new AtomicLong(1_000_000L);
		service          = new JailbreakService(jails, support.volumes, settingsSupplier, clock::get);

		inmate       = UUID.randomUUID();
		inmatePlayer = mock(Player.class);
		when(inmatePlayer.getUniqueId()).thenReturn(inmate);
		jails.detainPlayer(JAIL_ID, inmate);

		wall     = support.at(5, 65, 0);
		standing = support.at(5, 65, 2);
		util     = mockStatic(UniqueItemUtil.class);
	}

	@AfterEach
	void tearDown() {
		util.close();
	}

	private static Block block(Material type, Location at) {
		Block block = mock(Block.class);
		when(block.getType()).thenReturn(type);
		when(block.getLocation()).thenReturn(at);
		return block;
	}

	private Result hit() {
		return service.interact(inmate, wall, standing);
	}

	private Result hitAfter(long millis) {
		clock.addAndGet(millis);
		return hit();
	}

	@Test
	@DisplayName("holding for 8 s with an interact every 200 ms: STARTED, HOLDING, then DONE at 8000 ms, attempt forgotten")
	void holdEightSecondsBreaksOut() {
		assertEquals(Outcome.STARTED, hit().outcome());

		for (int step = 1; step < 40; step++) {
			assertEquals(Outcome.HOLDING, hitAfter(200).outcome(), "at " + step * 200 + " ms");
		}
		assertTrue(service.holding(inmate));

		Result done = hitAfter(200);

		assertEquals(Outcome.DONE, done.outcome());
		assertEquals(0, done.secondsLeft());
		assertFalse(service.holding(inmate), "a finished attempt is forgotten");
	}

	@Test
	@DisplayName("secondsLeft counts down, rounded up: 8 at the start, 8 at 200 ms, 7 at 1 s, 1 at 7.8 s")
	void secondsLeftRoundsUp() {
		assertEquals(8, hit().secondsLeft());
		assertEquals(8, hitAfter(200).secondsLeft());
		assertEquals(7, hitAfter(800).secondsLeft());
		Result last = null;
		for (int step = 0; step < 8; step++) last = hitAfter(800);
		assertEquals(Outcome.HOLDING, last.outcome());
		assertEquals(1, last.secondsLeft(), "7.4 s held: 0.6 s left rounds up to 1");
	}

	@Test
	@DisplayName("moving two blocks at 4 s cancels the attempt; the next interact starts a new one")
	void moveCancels() {
		hit();
		for (int step = 1; step <= 20; step++) hitAfter(200);

		clock.addAndGet(200);
		Result moved = service.interact(inmate, wall, support.at(5, 65, 4));

		assertEquals(Outcome.CANCELLED, moved.outcome());
		assertFalse(service.holding(inmate));
		assertEquals(Outcome.STARTED, hitAfter(200).outcome(), "a fresh attempt, the 4 s are lost");
	}

	@Test
	@DisplayName("moving up to one block keeps the attempt; the distance is measured from where it started")
	void smallMoveContinues() {
		hit();

		assertEquals(Outcome.HOLDING, service.interact(inmate, wall, support.at(5, 65, 2.9)).outcome(), "0.9 block");
		clock.addAndGet(200);
		assertEquals(Outcome.HOLDING, service.interact(inmate, wall, support.at(5, 65, 3.0)).outcome(),
		             "exactly one block is allowed");
		clock.addAndGet(200);
		assertEquals(Outcome.CANCELLED, service.interact(inmate, wall, support.at(5, 65, 3.2)).outcome(),
		             "1.2 blocks from the start, even if the last step was small");
	}

	@Test
	@DisplayName("no interact for more than a second (the player let go) cancels; exactly one second does not")
	void gapCancels() {
		hit();
		assertEquals(Outcome.HOLDING, hitAfter(1000).outcome(), "a gap of exactly 1 s is still holding");

		assertEquals(Outcome.CANCELLED, hitAfter(1001).outcome());
		assertFalse(service.holding(inmate));
		assertEquals(Outcome.STARTED, hitAfter(200).outcome());
	}

	@Test
	@DisplayName("switching to another block cancels the attempt")
	void otherBlockCancels() {
		hit();

		Result result = service.interact(inmate, support.at(6, 65, 0), standing);

		assertEquals(Outcome.CANCELLED, result.outcome());
		assertFalse(service.holding(inmate));
	}

	@Test
	@DisplayName("a position in another world, or with no world, cancels instead of throwing")
	void otherWorldPositionCancels() {
		hit();
		World elsewhere = mock(World.class);
		when(elsewhere.getName()).thenReturn("nether");

		assertEquals(Outcome.CANCELLED, service.interact(inmate, wall, new Location(elsewhere, 5, 65, 2)).outcome());

		hitAfter(200);
		assertEquals(Outcome.CANCELLED, service.interact(inmate, wall, new Location(null, 5, 65, 2)).outcome());
	}

	@Test
	@DisplayName("cancel() forgets the attempt and says whether there was one")
	void cancelForgets() {
		assertFalse(service.cancel(inmate), "nothing to cancel");
		hit();
		assertTrue(service.holding(inmate));

		assertTrue(service.cancel(inmate));
		assertFalse(service.holding(inmate));
		assertFalse(service.cancel(inmate));
		assertEquals(Outcome.STARTED, hit().outcome());
	}

	@Test
	@DisplayName("two inmates hold independently")
	void inmatesAreIndependent() {
		UUID other = UUID.randomUUID();
		hit();
		for (int step = 0; step < 20; step++) hitAfter(200);

		assertEquals(Outcome.STARTED, service.interact(other, wall, standing).outcome());
		assertEquals(4, hit().secondsLeft(), "the first inmate's 4 s are not reset by the second");
		assertEquals(8, service.interact(other, wall, standing).secondsLeft());
	}

	@Test
	@DisplayName("Hold_Seconds is read live: lowered to 3 s, the hold finishes at 3 s")
	void holdSecondsReadLive() {
		settings = new JailSettings(true, false, settings.quarry(), settings.commissary(), settings.yard(),
		                            new JailSettings.Jailbreak(true, "CRACKED_STONE_BRICKS", 3, true));
		hit();
		for (int step = 0; step < 14; step++) assertEquals(Outcome.HOLDING, hitAfter(200).outcome());

		assertEquals(Outcome.DONE, hitAfter(200).outcome(), "3000 ms held");
	}

	// ---- isWall ----

	@Test
	@DisplayName("isWall: cracked stone bricks inside the player's own cell block")
	void wallInsideOwnCells() {
		assertTrue(service.isWall(inmatePlayer, block(Material.CRACKED_STONE_BRICKS, wall)));
	}

	@Test
	@DisplayName("isWall: any other material is not a loose wall")
	void otherMaterialIsNotAWall() {
		assertFalse(service.isWall(inmatePlayer, block(Material.STONE_BRICKS, wall)));
		assertFalse(service.isWall(inmatePlayer, block(Material.STONE, wall)));
	}

	@Test
	@DisplayName("isWall: the right material outside the cell block, or in another jail's cell block, is not a wall")
	void outsideOwnCellsIsNotAWall() {
		assertFalse(service.isWall(inmatePlayer, block(Material.CRACKED_STONE_BRICKS, support.at(50, 65, 50))));
		assertFalse(service.isWall(inmatePlayer, block(Material.CRACKED_STONE_BRICKS, support.at(105, 65, 100))));
	}

	@Test
	@DisplayName("isWall: a block with no world is outside every volume")
	void nullWorldIsNotAWall() {
		assertFalse(service.isWall(inmatePlayer, block(Material.CRACKED_STONE_BRICKS, new Location(null, 5, 65, 0))));
	}

	@Test
	@DisplayName("isWall: a player no jail holds has no cell block")
	void noJailNoWall() {
		jails.releasePlayer(inmate);

		assertFalse(service.isWall(inmatePlayer, block(Material.CRACKED_STONE_BRICKS, wall)));
	}

	@Test
	@DisplayName("isWall: Jailbreak.Enabled false or the master switch off turns every wall off, read live")
	void disabledNoWall() {
		Block bricks = block(Material.CRACKED_STONE_BRICKS, wall);
		JailSettings on = settings;

		settings = new JailSettings(true, false, on.quarry(), on.commissary(), on.yard(),
		                            new JailSettings.Jailbreak(false, "CRACKED_STONE_BRICKS", 8, true));
		assertFalse(service.isWall(inmatePlayer, bricks));

		settings = new JailSettings(false, false, on.quarry(), on.commissary(), on.yard(), on.jailbreak());
		assertFalse(service.isWall(inmatePlayer, bricks));

		settings = on;
		assertTrue(service.isWall(inmatePlayer, bricks));
	}

	@Test
	@DisplayName("isWall: Wall_Material is read live from the settings")
	void wallMaterialReadLive() {
		settings = new JailSettings(true, false, settings.quarry(), settings.commissary(), settings.yard(),
		                            new JailSettings.Jailbreak(true, "MOSSY_STONE_BRICKS", 8, true));

		assertTrue(service.isWall(inmatePlayer, block(Material.MOSSY_STONE_BRICKS, wall)));
		assertFalse(service.isWall(inmatePlayer, block(Material.CRACKED_STONE_BRICKS, wall)));
	}

	// ---- canSmuggle ----

	private ItemStack stack(String key) {
		ItemStack item = mock(ItemStack.class);
		util.when(() -> UniqueItemUtil.getUniqueItemKey(item)).thenReturn(key);
		return item;
	}

	@Test
	@DisplayName("canSmuggle: a lockpick yes; bread, another unique item and null no")
	void onlyLockpicksAreSmuggled() {
		assertTrue(service.canSmuggle(inmatePlayer, stack("lockpick")));
		assertFalse(service.canSmuggle(inmatePlayer, stack(null)));
		assertFalse(service.canSmuggle(inmatePlayer, stack("handcuffs")));
		assertFalse(service.canSmuggle(inmatePlayer, null));
	}

	@Test
	@DisplayName("canSmuggle: Smuggle_Lockpicks false, Jailbreak.Enabled false or the master switch off: no")
	void smuggleSwitchedOff() {
		ItemStack pick = stack("lockpick");
		JailSettings on = settings;

		settings = new JailSettings(true, false, on.quarry(), on.commissary(), on.yard(),
		                            new JailSettings.Jailbreak(true, "CRACKED_STONE_BRICKS", 8, false));
		assertFalse(service.canSmuggle(inmatePlayer, pick));

		settings = new JailSettings(true, false, on.quarry(), on.commissary(), on.yard(),
		                            new JailSettings.Jailbreak(false, "CRACKED_STONE_BRICKS", 8, true));
		assertFalse(service.canSmuggle(inmatePlayer, pick));

		settings = new JailSettings(false, false, on.quarry(), on.commissary(), on.yard(), on.jailbreak());
		assertFalse(service.canSmuggle(inmatePlayer, pick));

		settings = on;
		assertTrue(service.canSmuggle(inmatePlayer, pick));
	}
}
