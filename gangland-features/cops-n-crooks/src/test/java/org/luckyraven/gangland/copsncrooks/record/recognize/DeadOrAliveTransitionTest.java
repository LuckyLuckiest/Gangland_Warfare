package org.luckyraven.gangland.copsncrooks.record.recognize;

import net.citizensnpcs.api.npc.NPC;
import org.bukkit.Bukkit;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.copsncrooks.detainment.DetainmentService;
import org.luckyraven.gangland.copsncrooks.npc.police.CopGroup;
import org.luckyraven.gangland.copsncrooks.npc.police.CopManager;
import org.luckyraven.gangland.copsncrooks.npc.police.config.CopTierConfig;
import org.luckyraven.gangland.copsncrooks.npc.police.npc.CopNpc;
import org.luckyraven.gangland.copsncrooks.npc.police.state.CopState;
import org.luckyraven.gangland.copsncrooks.npc.police.state.CuffLockRegistry;
import org.luckyraven.gangland.copsncrooks.npc.police.state.behavior.CombatBehavior;
import org.luckyraven.gangland.copsncrooks.npc.police.state.behavior.PursuingBehavior;
import org.luckyraven.gangland.npc.RetreatSettings;
import org.luckyraven.keystone.npc.NpcSquad;
import org.luckyraven.keystone.testkit.BukkitStatics;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link DeadOrAlive} against the shipped {@link CombatBehavior} and {@link PursuingBehavior} (0.22.0 lane recognized,
 * D-22-30, D-22-70): a surrender or a standoff is never overridden by Dead or Alive, and no cop-AI file is edited.
 */
@DisplayName("DeadOrAlive - surrender and standoff are never overridden")
class DeadOrAliveTransitionTest {

	private static final double CUFF_RADIUS  = 3.0;
	private static final double ALERT_RANGE  = 40.0;
	private static final long   RADIO_NOW    = 5_000L;
	private static final UUID   STEVE        = RecognizeFixture.STEVE;

	private BukkitStatics     bukkit;
	private RecognizeFixture  f;
	private CopManager        copManager;
	private CopGroup          group;
	private CopNpc            cop;
	private AtomicBoolean     flag;
	private DeadOrAlive       doa;
	private CombatBehavior    combat;
	private PursuingBehavior  pursuing;

	@BeforeEach
	void setUp() {
		bukkit = BukkitStatics.install();
		f      = new RecognizeFixture();
		RecognizeFixture.setLevel(f.wanted, 3);
		f.crime("Market", 1000);
		bukkit.statics().when(() -> Bukkit.getPlayer(STEVE)).thenReturn(f.player);

		group = mock(CopGroup.class);
		when(group.getTargetPlayerId()).thenReturn(STEVE);
		when(group.isCeaseFire()).thenReturn(false);
		when(group.isStandoff(anyLong())).thenReturn(false);

		cop  = chasingCop(f.player, group);
		flag = RecognizeFixture.statefulFlag(cop);
		copManager = mock(CopManager.class);
		when(copManager.getCopsForPlayer(STEVE)).thenReturn(List.of(cop));
		when(copManager.groupOf(STEVE)).thenReturn(group);

		doa = new DeadOrAlive(f.plugin, () -> f.online, f.users, f.fx.record, () -> f.fx.settings, f.messages, f.places,
		                      copManager, () -> RADIO_NOW);

		combat   = new CombatBehavior(4.0, ALERT_RANGE, mock(DetainmentService.class), RetreatSettings.DEFAULT);
		pursuing = new PursuingBehavior(CUFF_RADIUS, ALERT_RANGE, 80.0, 120, mock(DetainmentService.class),
		                                new CuffLockRegistry(), RetreatSettings.DEFAULT);
	}

	@AfterEach
	void tearDown() {
		bukkit.close();
	}

	/** A cop one block from {@code target}, inside cuff range with line of sight, in {@code group}. */
	private CopNpc chasingCop(Player target, CopGroup of) {
		CopNpc created  = f.cop("Officer Bob", 2.0, f.world);
		UUID   targetId = target.getUniqueId();
		when(created.getTargetPlayerId()).thenReturn(targetId);
		when(created.getGroup()).thenReturn(of);
		when(created.squadFor(target)).thenReturn(new NpcSquad());
		when(created.distanceTo((LivingEntity) target)).thenReturn(CUFF_RADIUS - 1);
		when(created.canAttack()).thenReturn(true);
		when(created.hasLineOfSight((LivingEntity) target)).thenReturn(true);
		when(created.hasLineOfSight(target)).thenReturn(true);
		when(created.getTierConfig()).thenReturn(mock(CopTierConfig.class));
		NPC npc = mock(NPC.class);
		when(npc.getUniqueId()).thenReturn(UUID.randomUUID());
		when(created.getNpc()).thenReturn(npc);
		return created;
	}

	@Test
	@DisplayName("without a surrender the flagged cop in cuff range goes straight to COMBAT (the rule is live)")
	void flaggedCop_goesToCombat() {
		doa.tick();
		assertTrue(flag.get());

		pursuing.tick(cop);

		verify(cop).transitionTo(CopState.COMBAT);
		verify(cop, never()).transitionTo(CopState.CUFFING);
	}

	@Test
	@DisplayName("cops in COMBAT with the DoA flag, then a surrender (cease-fire): CombatBehavior sends them to PURSUING, the next DoA tick re-applies nothing, PursuingBehavior goes to CUFFING, not COMBAT")
	void surrenderAfterDoA_copsStopShooting() {
		doa.tick();
		assertTrue(flag.get());
		when(group.isCeaseFire()).thenReturn(true);
		clearInvocations(cop);

		combat.tick(cop);
		verify(cop).transitionTo(CopState.PURSUING);
		verify(cop, never()).attack(any(Player.class));

		doa.tick();
		verify(cop, never()).setCombatForced(true);
		assertFalse(flag.get());

		clearInvocations(cop);
		pursuing.tick(cop);
		verify(cop).transitionTo(CopState.CUFFING);
		verify(cop, never()).transitionTo(CopState.COMBAT);
	}

	@Test
	@DisplayName("a standoff after DoA: the flag DoA raised is lowered, no flag is raised again, and a cop in cuff range goes to CUFFING exactly like a control cop that never carried the flag")
	void standoffAfterDoA_holds() {
		doa.tick();
		assertTrue(flag.get(), "the rule was live before the standoff");
		CopNpc controlCop = chasingCop(f.player, group);
		RecognizeFixture.statefulFlag(controlCop);
		when(group.isStandoff(RADIO_NOW)).thenReturn(true);
		clearInvocations(cop);

		doa.tick();
		doa.tick();

		assertFalse(flag.get(), "the standoff lowered the flag DoA raised");
		verify(cop, never()).setCombatForced(true);
		clearInvocations(cop);

		pursuing.tick(cop);
		pursuing.tick(controlCop);

		verify(cop).transitionTo(CopState.CUFFING);
		verify(cop, never()).transitionTo(CopState.COMBAT);
		verify(controlCop).transitionTo(CopState.CUFFING);
		verify(controlCop, never()).transitionTo(CopState.COMBAT);
	}
}
