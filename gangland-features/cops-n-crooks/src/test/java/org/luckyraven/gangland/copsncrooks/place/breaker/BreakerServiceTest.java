package org.luckyraven.gangland.copsncrooks.place.breaker;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.FallingBlock;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.metadata.MetadataValue;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.copsncrooks.npc.police.npc.CopNpc;
import org.luckyraven.gangland.copsncrooks.place.AdminRegionRegistry;
import org.luckyraven.gangland.copsncrooks.place.SetupPoint;
import org.luckyraven.gangland.copsncrooks.place.SetupPointRegistry;
import org.luckyraven.gangland.copsncrooks.place.breaker.BreakerService.Cause;
import org.luckyraven.gangland.copsncrooks.place.breaker.BreakerService.Outcome;
import org.luckyraven.gangland.copsncrooks.place.breaker.BreakerService.Result;
import org.luckyraven.gangland.copsncrooks.record.RecordLogCapture;
import org.luckyraven.gangland.copsncrooks.wanted.evasion.ChaseArcs;
import org.luckyraven.gangland.copsncrooks.world.TempBlockSet;
import org.luckyraven.gangland.copsncrooks.world.TempBlocks;
import org.luckyraven.gangland.core.wanted.WantedCause;
import org.luckyraven.keystone.persistence.repository.IRepository;
import org.luckyraven.keystone.testkit.BukkitStatics;
import org.mockito.ArgumentCaptor;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Lane breakers, P-PB-2, P-PB-3, P-PB-4, P-PB-5: {@link BreakerService} fires a breaker through {@link TempBlocks}, drops
 * cosmetic falling blocks, stuns the cops near the structure and counts it on the shooter's chase arc. The structure is
 * the 3x3x3 cuboid (0,64,0)-(2,66,2); its trigger block is (10,65,10).
 */
@SuppressWarnings("unchecked")
@DisplayName("BreakerService - structure to air through temp blocks, stun, report")
class BreakerServiceTest {

	private static final BreakerSettings SPEC = new BreakerSettings(true, 90, 6.0, 2, 5, 4.0, 400, true, true);

	private final BukkitStatics       bukkit      = BukkitStatics.install();
	private final World               world       = mock(World.class);
	private final AdminRegionRegistry regions     = new AdminRegionRegistry(mock(IRepository.class));
	private final SetupPointRegistry  points      = new SetupPointRegistry(mock(IRepository.class));
	private final TempBlocks          tempBlocks  = mock(TempBlocks.class);
	private final List<CopNpc>        cops        = new ArrayList<>();
	private final AtomicLong          clock       = new AtomicLong(1_000_000L);
	private final ChaseArcs           arcs        = new ChaseArcs(clock::get);
	private final BlockData           air         = mock(BlockData.class);
	private final BlockData           planksData  = mock(BlockData.class);
	private final JavaPlugin          plugin      = mock(JavaPlugin.class);
	private final Map<String, Block>  blocks      = new HashMap<>();
	/** Keys of the blocks TempBlocks.place turned to AIR and has not restored: they read AIR and are temporary. */
	private final Set<String>         turned      = new HashSet<>();
	private final List<FallingBlock>  fallers     = new ArrayList<>();
	private final UUID                shooterId   = UUID.randomUUID();
	private final Player              shooter     = mock(Player.class);

	private BreakerSettings settings = SPEC;
	private BreakerService  service;

	@BeforeEach
	void setUp() {
		when(world.getName()).thenReturn("world");
		bukkit.statics().when(() -> Bukkit.getWorld("world")).thenReturn(world);
		when(world.getBlockAt(anyInt(), anyInt(), anyInt())).thenAnswer(
				invocation -> block(invocation.getArgument(0), invocation.getArgument(1), invocation.getArgument(2)));
		when(world.spawnFallingBlock(any(Location.class), any(BlockData.class))).thenAnswer(invocation -> {
			FallingBlock faller = mock(FallingBlock.class);
			fallers.add(faller);
			return faller;
		});
		when(tempBlocks.place(anyString(), anyMap(), anyLong())).thenAnswer(invocation -> {
			Map<Location, BlockData> changes = invocation.getArgument(1);
			for (Location at : changes.keySet()) {
				turned.add(key(at.getBlockX(), at.getBlockY(), at.getBlockZ()));
			}
			return new TempBlockSet(7L, invocation.getArgument(0), new ArrayList<>(changes.keySet()), 0L);
		});
		when(tempBlocks.isTemporary(any(Block.class))).thenAnswer(invocation -> {
			Block asked = invocation.getArgument(0);
			return turned.contains(key(asked.getX(), asked.getY(), asked.getZ()));
		});
		when(shooter.getUniqueId()).thenReturn(shooterId);
		when(shooter.getName()).thenReturn("Steve");

		service = new BreakerService(plugin, regions, points, tempBlocks, () -> cops, () -> settings, arcs, () -> air,
		                             () -> PotionEffectType.SLOW);
	}

	@AfterEach
	void tearDown() {
		bukkit.close();
	}

	private static String key(int x, int y, int z) {
		return x + "," + y + "," + z;
	}

	private Block block(int x, int y, int z) {
		return blocks.computeIfAbsent(key(x, y, z), key -> solid(x, y, z, Material.AIR));
	}

	/** The restore ran: every turned block is its original again and no longer temporary. */
	private void rebuild() {
		turned.clear();
	}

	/**
	 * A block mock whose state follows {@link #turned}: once TempBlocks.place has turned it, it reads AIR with the AIR
	 * data (so an implementation reading the block after the place sees what the server would show); before, its type.
	 */
	private Block solid(int x, int y, int z, Material type) {
		String key   = key(x, y, z);
		Block  block = mock(Block.class);
		when(block.getType()).thenAnswer(invocation -> turned.contains(key) ? Material.AIR : type);
		when(block.isEmpty()).thenAnswer(invocation -> turned.contains(key) || type == Material.AIR);
		when(block.getBlockData()).thenAnswer(invocation -> turned.contains(key) ? air : planksData);
		when(block.getWorld()).thenReturn(world);
		when(block.getX()).thenReturn(x);
		when(block.getY()).thenReturn(y);
		when(block.getZ()).thenReturn(z);
		when(block.getLocation()).thenReturn(new Location(world, x, y, z));
		return block;
	}

	/** Planks everywhere in the cuboid, a breaker region of that name and its trigger block at (10, 65, 10). */
	private void structure(String name, int x1, int y1, int z1, int x2, int y2, int z2) {
		for (int x = x1; x <= x2; x++) {
			for (int y = y1; y <= y2; y++) {
				for (int z = z1; z <= z2; z++) {
					blocks.put(x + "," + y + "," + z, solid(x, y, z, Material.OAK_PLANKS));
				}
			}
		}
		regions.create(name, new Location(world, x1, y1, z1), new Location(world, x2, y2, z2), "breaker");
		points.create(SetupPoint.BREAKER_TRIGGER, name, new Location(world, 10, 65, 10));
	}

	private void bankWall() {
		structure("Bank Wall", 0, 64, 0, 2, 66, 2);
	}

	private CopNpc cop(World in, double x) {
		CopNpc       cop    = mock(CopNpc.class);
		LivingEntity entity = mock(LivingEntity.class);
		when(entity.getLocation()).thenReturn(new Location(in, x, 64, 1));
		when(cop.getEntity()).thenReturn(entity);
		when(cop.isValid()).thenReturn(true);
		cops.add(cop);
		return cop;
	}

	private Map<Location, BlockData> placedChanges(int restoreSecondsExpected) {
		ArgumentCaptor<Map<Location, BlockData>> changes = ArgumentCaptor.forClass(Map.class);
		verify(tempBlocks).place(eq("breaker:Bank Wall"), changes.capture(), eq(restoreSecondsExpected * 1000L));
		return changes.getValue();
	}

	// ---- P-PB-2: the structure turns to air through temp blocks ----

	@Test
	@DisplayName("fire turns the 3x3x3 planks structure to AIR through TempBlocks.place: owner breaker:<name>, 27 blocks, 90 s")
	void fire_turnsStructureToAirViaTempBlocks() {
		bankWall();

		Outcome outcome = service.fire("Bank Wall", shooter, Cause.ARROW);

		assertEquals(Result.FIRED, outcome.result());
		assertEquals(27, outcome.blocks());
		Map<Location, BlockData> changes = placedChanges(90);
		assertEquals(27, changes.size());
		Set<Location> expected = new HashSet<>();
		for (int x = 0; x <= 2; x++) {
			for (int y = 64; y <= 66; y++) {
				for (int z = 0; z <= 2; z++) {
					expected.add(new Location(world, x, y, z));
				}
			}
		}
		assertEquals(expected, changes.keySet());
		assertTrue(changes.values().stream().allMatch(data -> data == air), "every block becomes the AIR data");
	}

	@Test
	@DisplayName("air blocks of the cuboid are skipped: 9 of 27 empty -> 18 changed")
	void airBlocksAreSkipped() {
		bankWall();
		for (int x = 0; x <= 2; x++) {
			for (int z = 0; z <= 2; z++) {
				blocks.put(x + ",65," + z, solid(x, 65, z, Material.AIR));
			}
		}

		Outcome outcome = service.fire("Bank Wall", shooter, Cause.ARROW);

		assertEquals(18, outcome.blocks());
		assertEquals(18, placedChanges(90).size());
	}

	@Test
	@DisplayName("a structure with no solid block fires nothing: EMPTY, no TempBlocks.place call, no cop stunned")
	void emptyStructure() {
		bankWall();
		for (int x = 0; x <= 2; x++) {
			for (int y = 64; y <= 66; y++) {
				for (int z = 0; z <= 2; z++) {
					blocks.put(x + "," + y + "," + z, solid(x, y, z, Material.AIR));
				}
			}
		}
		cop(world, 4);

		Outcome outcome = service.fire("Bank Wall", shooter, Cause.ARROW);

		assertEquals(Result.EMPTY, outcome.result());
		assertEquals(0, outcome.blocks());
		verify(tempBlocks, never()).place(anyString(), anyMap(), anyLong());
		verify(cops.get(0).getEntity(), never()).damage(anyDouble());
	}

	@Test
	@DisplayName("Max_Blocks caps the fall: a 600-block structure changes 400")
	void maxBlocksCap() {
		structure("Bank Wall", 0, 64, 0, 9, 69, 9);

		Outcome outcome = service.fire("Bank Wall", shooter, Cause.ARROW);

		assertEquals(400, outcome.blocks());
		assertEquals(400, placedChanges(90).size());
	}

	@Test
	@DisplayName("the settings are read per fire: Max_Blocks 5 and Restore_Seconds 30 are used")
	void settingsAreLive() {
		bankWall();
		settings = new BreakerSettings(true, 30, 6.0, 2, 5, 4.0, 5, true, true);

		Outcome outcome = service.fire("Bank Wall", shooter, Cause.ARROW);

		assertEquals(5, outcome.blocks());
		assertEquals(5, placedChanges(30).size());
	}

	@Test
	@DisplayName("Enabled false: DISABLED, nothing changes")
	void disabled() {
		bankWall();
		settings = new BreakerSettings(false, 90, 6.0, 2, 5, 4.0, 400, true, true);

		Outcome outcome = service.fire("Bank Wall", shooter, Cause.ARROW);

		assertEquals(Result.DISABLED, outcome.result());
		verify(tempBlocks, never()).place(anyString(), anyMap(), anyLong());
		assertTrue(fallers.isEmpty());
	}

	@Test
	@DisplayName("an unknown name, a region without the breaker tag, and a region in an unloaded world are UNKNOWN: nothing changes, no throw")
	void unknownBreaker() {
		bankWall();
		regions.create("Docks", new Location(world, 20, 64, 20), new Location(world, 22, 66, 22), "district");
		points.create(SetupPoint.BREAKER_TRIGGER, "Docks", new Location(world, 25, 65, 25));
		World gone = mock(World.class);
		when(gone.getName()).thenReturn("gone");
		regions.create("Lost", new Location(gone, 0, 64, 0), new Location(gone, 2, 66, 2), "breaker");
		points.create(SetupPoint.BREAKER_TRIGGER, "Lost", new Location(gone, 10, 65, 10));

		assertEquals(Result.UNKNOWN, service.fire("Nope", shooter, Cause.ARROW).result());
		assertEquals(Result.UNKNOWN, service.fire("Docks", shooter, Cause.ARROW).result());
		assertEquals(Result.UNKNOWN, service.fire("Lost", shooter, Cause.ARROW).result());

		verify(tempBlocks, never()).place(anyString(), anyMap(), anyLong());
	}

	@Test
	@DisplayName("a district of the same name created first does not hijack the breaker: only the breaker-tagged cuboid falls")
	void sameNameDistrictIsIgnored() {
		for (int x = 20; x <= 22; x++) {
			for (int y = 64; y <= 66; y++) {
				for (int z = 20; z <= 22; z++) {
					blocks.put(key(x, y, z), solid(x, y, z, Material.STONE_BRICKS));
				}
			}
		}
		regions.create("Bank Wall", new Location(world, 20, 64, 20), new Location(world, 22, 66, 22), "district");
		bankWall();

		Outcome outcome = service.fire("Bank Wall", shooter, Cause.ARROW);

		assertEquals(Result.FIRED, outcome.result());
		Map<Location, BlockData> changes = placedChanges(90);
		assertEquals(27, changes.size());
		assertTrue(changes.keySet().stream().allMatch(at -> at.getBlockX() <= 2), "only the breaker cuboid (0..2) falls");
	}

	// ---- P-PB-4: a fired breaker cannot fire again until rebuilt ----

	@Test
	@DisplayName("a second fire while the blocks are still temporary is refused (NOT_REBUILT); once they are back it fires again")
	void cannotRefireUntilRebuilt() {
		bankWall();
		assertEquals(Result.FIRED, service.fire("Bank Wall", shooter, Cause.ARROW).result());

		Outcome refused = service.fire("Bank Wall", shooter, Cause.BULLET);

		assertEquals(Result.NOT_REBUILT, refused.result());
		verify(tempBlocks, times(1)).place(anyString(), anyMap(), anyLong());

		rebuild();

		assertEquals(Result.FIRED, service.fire("Bank Wall", shooter, Cause.BULLET).result());
		verify(tempBlocks, times(2)).place(anyString(), anyMap(), anyLong());
	}

	@Test
	@DisplayName("the re-fire guard does not live in memory: a fresh service (a restart mid-restore) still refuses while the blocks are temporary")
	void refireAfterRestartStillRefused() {
		bankWall();
		assertEquals(Result.FIRED, service.fire("Bank Wall", shooter, Cause.ARROW).result());
		int visuals = fallers.size();
		BreakerService restarted = new BreakerService(plugin, regions, points, tempBlocks, () -> cops, () -> settings, arcs,
		                                              () -> air, () -> PotionEffectType.SLOW);

		assertEquals(Result.NOT_REBUILT, restarted.fire("Bank Wall", shooter, Cause.ARROW).result());
		verify(tempBlocks, times(1)).place(anyString(), anyMap(), anyLong());
		assertEquals(visuals, fallers.size());

		rebuild();

		assertEquals(Result.FIRED, restarted.fire("Bank Wall", shooter, Cause.ARROW).result());
	}

	@Test
	@DisplayName("a refused re-fire stuns nobody, spawns no falling block and does not count on the report")
	void refusedFireHasNoEffects() {
		bankWall();
		arcs.start(shooterId, WantedCause.CRIME, 3);
		service.fire("Bank Wall", shooter, Cause.ARROW);
		int visuals = fallers.size();
		CopNpc late = cop(world, 4);

		service.fire("Bank Wall", shooter, Cause.ARROW);

		assertEquals(visuals, fallers.size());
		verify(late.getEntity(), never()).damage(anyDouble());
		assertEquals(1, arcs.arc(shooterId).breakers());
	}

	// ---- P-PB-3: stun ----

	@Test
	@DisplayName("a cop 4 blocks from the structure gets Slowness II for 5 s and 4 damage; a cop 9 away and a cop in another world get nothing")
	void stunsCopsInRadiusOnly() {
		bankWall();
		CopNpc near = cop(world, 7);
		CopNpc far  = cop(world, 12);
		World other = mock(World.class);
		when(other.getName()).thenReturn("nether");
		CopNpc elsewhere = cop(other, 3);

		Outcome outcome = service.fire("Bank Wall", shooter, Cause.ARROW);

		assertEquals(1, outcome.stunned());
		ArgumentCaptor<PotionEffect> effect = ArgumentCaptor.forClass(PotionEffect.class);
		verify(near.getEntity()).addPotionEffect(effect.capture());
		assertEquals(PotionEffectType.SLOW, effect.getValue().getType());
		assertEquals(1, effect.getValue().getAmplifier(), "Slowness_Level 2 is amplifier 1");
		assertEquals(100, effect.getValue().getDuration(), "5 s = 100 ticks");
		verify(near.getEntity()).damage(4.0);
		verify(far.getEntity(), never()).addPotionEffect(any(PotionEffect.class));
		verify(far.getEntity(), never()).damage(anyDouble());
		verify(elsewhere.getEntity(), never()).addPotionEffect(any(PotionEffect.class));
		verify(elsewhere.getEntity(), never()).damage(anyDouble());
	}

	@Test
	@DisplayName("a cop standing inside the structure is stunned too; a cop with no entity or one that is not valid is skipped without error")
	void insideCopStunnedAndBrokenCopsSkipped() {
		bankWall();
		CopNpc inside = cop(world, 1);
		CopNpc noEntity = mock(CopNpc.class);
		when(noEntity.isValid()).thenReturn(true);
		cops.add(noEntity);
		CopNpc invalid = cop(world, 2);
		when(invalid.isValid()).thenReturn(false);

		Outcome outcome = service.fire("Bank Wall", shooter, Cause.BULLET);

		assertEquals(1, outcome.stunned());
		verify(inside.getEntity()).damage(4.0);
		verify(invalid.getEntity(), never()).damage(anyDouble());
	}

	@Test
	@DisplayName("Stun_Radius, Slowness_Level, Slowness_Seconds and Damage come from the settings")
	void stunUsesSettings() {
		bankWall();
		settings = new BreakerSettings(true, 90, 2.0, 3, 8, 1.5, 400, true, true);
		CopNpc close   = cop(world, 4);
		CopNpc notNear = cop(world, 7);

		service.fire("Bank Wall", shooter, Cause.ARROW);

		ArgumentCaptor<PotionEffect> effect = ArgumentCaptor.forClass(PotionEffect.class);
		verify(close.getEntity()).addPotionEffect(effect.capture());
		assertEquals(2, effect.getValue().getAmplifier());
		assertEquals(160, effect.getValue().getDuration());
		verify(close.getEntity()).damage(1.5);
		verify(notNear.getEntity(), never()).damage(anyDouble());
	}

	// ---- cosmetic falling blocks ----

	@Test
	@DisplayName("27 cosmetic falling blocks of the ORIGINAL block data (read before the place turns them to air): no drop, no hurt, not persistent, tagged")
	void fallingBlocksAreCosmeticAndTagged() {
		bankWall();

		service.fire("Bank Wall", shooter, Cause.ARROW);

		verify(world, times(27)).spawnFallingBlock(any(Location.class), eq(planksData));
		assertEquals(27, fallers.size());
		for (FallingBlock faller : fallers) {
			verify(faller).setDropItem(false);
			verify(faller).setHurtEntities(false);
			verify(faller).setPersistent(false);
			verify(faller).setMetadata(eq(BreakerService.FALLING_TAG), any(MetadataValue.class));
		}
	}

	@Test
	@DisplayName("at most MAX_VISUALS (100) falling blocks per fire, though 400 blocks change")
	void visualsAreCapped() {
		structure("Bank Wall", 0, 64, 0, 9, 69, 9);

		service.fire("Bank Wall", shooter, Cause.ARROW);

		assertEquals(100, BreakerService.MAX_VISUALS);
		assertEquals(BreakerService.MAX_VISUALS, fallers.size());
	}

	// ---- P-PB-5: report ----

	@Test
	@DisplayName("a shooter with an active chase arc gets +1 breaker; the count adds up over fires")
	void reportCountsOnShootersArc() {
		bankWall();
		arcs.start(shooterId, WantedCause.CRIME, 3);

		service.fire("Bank Wall", shooter, Cause.ARROW);
		rebuild();
		service.fire("Bank Wall", shooter, Cause.BULLET);

		assertEquals(2, arcs.arc(shooterId).breakers());
	}

	@Test
	@DisplayName("a shooter with no chase, and a non-player shooter (null), fire it without error and without an arc")
	void shooterWithoutArcOrNull() {
		bankWall();

		assertEquals(Result.FIRED, service.fire("Bank Wall", shooter, Cause.ARROW).result());
		assertFalse(arcs.has(shooterId));

		rebuild();
		assertEquals(Result.FIRED, service.fire("Bank Wall", null, Cause.ARROW).result());
	}

	// ---- trigger lookup ----

	@Test
	@DisplayName("breakerAt finds the breaker whose trigger is that exact block, and nothing for a neighbour or another world")
	void breakerAt_matchesTriggerBlockOnly() {
		bankWall();
		World other = mock(World.class);
		when(other.getName()).thenReturn("nether");

		Block trigger = solid(10, 65, 10, Material.RED_CONCRETE);
		Block beside  = solid(10, 65, 11, Material.RED_CONCRETE);
		Block nether  = solid(10, 65, 10, Material.RED_CONCRETE);
		when(nether.getWorld()).thenReturn(other);
		when(nether.getLocation()).thenReturn(new Location(other, 10, 65, 10));

		assertEquals("Bank Wall", service.breakerAt(trigger));
		assertNull(service.breakerAt(beside));
		assertNull(service.breakerAt(nether));
	}

	@Test
	@DisplayName("breakerAt ignores trigger points of other kinds (a pickup point at the same block)")
	void breakerAt_ignoresOtherPointKinds() {
		points.create(SetupPoint.PICKUP, "Dock", new Location(world, 5, 64, 5));

		assertNull(service.breakerAt(solid(5, 64, 5, Material.STONE)));
	}

	// ---- log ----

	@Test
	@DisplayName("one debug line 'BREAKER fire <name> by=<player> blocks=<n> stunned=<k>' per fire")
	void logLine() {
		bankWall();
		cop(world, 4);

		try (RecordLogCapture capture = new RecordLogCapture(BreakerService.class)) {
			service.fire("Bank Wall", shooter, Cause.ARROW);

			List<String> lines = capture.lines("BREAKER fire");
			assertEquals(1, lines.size(), lines.toString());
			assertEquals("BREAKER fire Bank Wall by=Steve blocks=27 stunned=1", lines.get(0));
		}
	}

	// ---- judge-fix r1 ----

	@Test
	@DisplayName("TempBlocks.place changes nothing (empty set): no falling blocks, no stun, no damage, no arc count, not FIRED")
	void placeChangesNothing_noVisualsNoStunNoCount() {
		bankWall();
		arcs.start(shooterId, WantedCause.CRIME, 3);
		CopNpc near = cop(world, 1);
		when(tempBlocks.place(anyString(), anyMap(), anyLong())).thenReturn(
				new TempBlockSet(7L, "breaker:Bank Wall", new ArrayList<>(), 0L));

		Outcome outcome = service.fire("Bank Wall", shooter, Cause.ARROW);

		assertEquals(Result.EMPTY, outcome.result());
		assertEquals(0, outcome.blocks());
		assertEquals(0, outcome.stunned());
		verify(world, never()).spawnFallingBlock(any(Location.class), any(BlockData.class));
		verify(near.getEntity(), never()).addPotionEffect(any(PotionEffect.class));
		verify(near.getEntity(), never()).damage(anyDouble());
		assertEquals(0, arcs.arc(shooterId).breakers());
	}

	@Test
	@DisplayName("Damage 0 = no damage: a stunned cop is slowed but entity.damage is never called")
	void zeroDamageNeverCallsDamage() {
		bankWall();
		settings = new BreakerSettings(true, 90, 6.0, 2, 5, 0.0, 400, true, true);
		CopNpc near = cop(world, 1);

		Outcome outcome = service.fire("Bank Wall", shooter, Cause.ARROW);

		assertEquals(1, outcome.stunned());
		verify(near.getEntity()).addPotionEffect(any(PotionEffect.class));
		verify(near.getEntity(), never()).damage(anyDouble());
	}

}
