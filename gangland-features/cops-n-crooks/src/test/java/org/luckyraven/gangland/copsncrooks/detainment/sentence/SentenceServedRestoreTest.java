package org.luckyraven.gangland.copsncrooks.detainment.sentence;

import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.copsncrooks.combo.KillCombo;
import org.luckyraven.gangland.copsncrooks.detainment.DetainmentRegistry;
import org.luckyraven.gangland.copsncrooks.detainment.DetainmentService;
import org.luckyraven.gangland.copsncrooks.detainment.DetainmentState;
import org.luckyraven.gangland.copsncrooks.detainment.inventory.SeizedInventoryService;
import org.luckyraven.gangland.copsncrooks.detainment.message.DetainmentMessageContract;
import org.luckyraven.gangland.copsncrooks.detainment.paperwork.PaperworkItemFactory;
import org.luckyraven.gangland.copsncrooks.detainment.release.ReleaseExitContract;
import org.luckyraven.gangland.copsncrooks.detainment.release.ReleasePipeline;
import org.luckyraven.gangland.copsncrooks.detainment.sound.DetainmentSoundContract;
import org.luckyraven.gangland.copsncrooks.detainment.transit.TransitService;
import org.luckyraven.gangland.copsncrooks.jail.JailRegistry;
import org.luckyraven.gangland.copsncrooks.support.FakeRepository;
import org.luckyraven.gangland.copsncrooks.wanted.WantedMessages;
import org.luckyraven.keystone.testkit.BukkitStatics;
import org.luckyraven.keystone.util.ActionBarManager;
import org.luckyraven.keystone.util.ChatUtil;
import org.mockito.MockedStatic;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

/**
 * 0.23.2 post-merge gate item 4 (SERVED-1): a served sentence with seized items. The real {@link SentenceService} calls
 * the real {@link ReleasePipeline}: the Paperwork is stripped, the seized inventory is restored, the release runs, and
 * only then does the Sentence served title show.
 */
@DisplayName("Served sentence with seized items - strip, restore, release, then the Served title")
class SentenceServedRestoreTest {

	private static final UUID   PLAYER_ID = UUID.fromString("00000000-0000-0000-0000-0000000000b4");
	private static final String SERVED    = "SERVED";

	private final List<String> events = new ArrayList<>();
	private final AtomicLong   now    = new AtomicLong(1_000_000_000L);

	private BukkitStatics                  bukkit;
	private MockedStatic<ActionBarManager> actionBar;
	private MockedStatic<ChatUtil>         chat;
	private SentenceService                sentence;
	private Player                         player;

	@BeforeEach
	void setUp() {
		bukkit    = BukkitStatics.install();
		actionBar = mockStatic(ActionBarManager.class);
		chat      = mockStatic(ChatUtil.class, call -> {
			if (call.getMethod().getName().equals("sendTitle")) {
				events.add("title:" + call.getArgument(1));
				return null;
			}
			return null;
		});

		player = mock(Player.class);
		when(player.getUniqueId()).thenReturn(PLAYER_ID);
		when(player.getName()).thenReturn("Inmate");
		when(player.isOnline()).thenReturn(true);

		PlayerInventory inventory = mock(PlayerInventory.class);
		ItemStack       paperwork = mock(ItemStack.class);
		when(player.getInventory()).thenReturn(inventory);
		when(inventory.getContents()).thenReturn(new ItemStack[] {null, null, paperwork});
		doAnswer(call -> events.add("strip")).when(inventory).setItem(anyInt(), any());

		PaperworkItemFactory paperworkFactory = mock(PaperworkItemFactory.class);
		when(paperworkFactory.isPaperwork(paperwork)).thenReturn(true);

		DetainmentRegistry registry   = new DetainmentRegistry(new FakeRepository<>(), new JailRegistry());
		DetainmentService  detainment = mock(DetainmentService.class);
		when(detainment.isJailed(player)).thenReturn(true);
		when(detainment.getState(player)).thenReturn(DetainmentState.JAILED);
		doAnswer(call -> events.add("released")).when(detainment).release(any());

		SeizedInventoryService seized = mock(SeizedInventoryService.class);
		when(seized.has(PLAYER_ID)).thenReturn(true);
		when(seized.restore(player)).thenAnswer(call -> {
			events.add("restore");
			return true;
		});

		ReleasePipeline pipeline = new ReleasePipeline(detainment, registry, seized, mock(TransitService.class),
		                                               paperworkFactory, mock(ReleaseExitContract.class),
		                                               mock(KillCombo.class), mock(WantedMessages.class));

		DetainmentMessageContract messages = mock(DetainmentMessageContract.class);
		when(messages.sentenceCompleteTitle()).thenReturn(SERVED);
		when(messages.sentenceCompleteSubtitle()).thenReturn("served-sub");

		sentence = new SentenceService(mock(JavaPlugin.class), registry, detainment, pipeline, messages,
		                               mock(DetainmentSoundContract.class), now::get);

		registry.setState(PLAYER_ID, DetainmentState.JAILED);
		registry.getDetainedPlayers().get(PLAYER_ID).setSentenceExpiresAt(now.get() - 1_000L);
	}

	@AfterEach
	void tearDown() {
		chat.close();
		actionBar.close();
		bukkit.close();
	}

	@Test
	@DisplayName("the Paperwork goes first, then the restore, the release, and the Served title last")
	void stripRestoreRelease_thenServedTitle() {
		sentence.tick(player);

		int strip    = events.indexOf("strip");
		int restore  = events.indexOf("restore");
		int released = events.indexOf("released");
		int served   = events.indexOf("title:" + SERVED);
		assertTrue(strip >= 0 && restore > strip && released > restore && served > released, events.toString());
	}
}
