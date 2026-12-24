package org.luckyraven.gangland.copsncrooks.detainment;

import com.cryptomorin.xseries.XPotion;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.copsncrooks.config.CopsNCrooksModuleConfig;
import org.luckyraven.gangland.copsncrooks.detainment.message.DetainmentMessageContract;
import org.luckyraven.gangland.copsncrooks.jail.JailRegistry;
import org.luckyraven.gangland.copsncrooks.jail.JailService;
import org.luckyraven.gangland.copsncrooks.support.FakeRepository;
import org.luckyraven.keystone.bean.autowire.DependencyContainer;
import org.luckyraven.keystone.inventory.prompt.PromptResponse;
import org.luckyraven.keystone.inventory.prompt.RecordingTextPrompts;
import org.luckyraven.keystone.permission.PermissionManager;
import org.luckyraven.keystone.testkit.BukkitStatics;
import org.luckyraven.keystone.util.ActionBarManager;
import org.luckyraven.keystone.util.ChatUtil;
import org.mockito.MockedStatic;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

/** T-1292: closing the window of an arrested player ends no question in chat, so he could still answer it. */
@DisplayName("DetainmentService - an arrest ends the text question that waits for the player")
class DetainmentServiceQuestionTest {

	private final RecordingTextPrompts prompts = new RecordingTextPrompts();
	/** Whether he was restrained when the question ended: a menu that reopens then must be refused. */
	private final List<Boolean>        ended   = new ArrayList<>();

	private BukkitStatics                  bukkit;
	private MockedStatic<ActionBarManager> actionBar;
	private MockedStatic<ChatUtil>         chat;
	private MockedStatic<XPotion>          xpotion;
	private DetainmentService              service;
	private Player                         player;

	@BeforeEach
	void setUp() {
		bukkit    = BukkitStatics.install();
		actionBar = mockStatic(ActionBarManager.class);
		chat      = mockStatic(ChatUtil.class);
		xpotion   = mockStatic(XPotion.class);
		xpotion.when(() -> XPotion.of(anyString())).thenReturn(Optional.empty());

		DetainmentRegistry registry = new DetainmentRegistry(new FakeRepository<>(), new JailRegistry());
		service = new CopsNCrooksModuleConfig(mock(JavaPlugin.class), new DependencyContainer())
				.detainmentService(registry, mock(JailService.class), mock(DetainmentMessageContract.class),
				                   mock(PermissionManager.class), prompts);

		player = mock(Player.class);
		when(player.getUniqueId()).thenReturn(UUID.randomUUID());
		when(player.getLocation()).thenReturn(new Location(null, 1, 64, 1));
		prompts.prompt(player)
		       .onSubmit((who, text) -> PromptResponse.close())
		       .onClose(who -> ended.add(service.isRestrained(who)))
		       .open();
	}

	@AfterEach
	void tearDown() {
		xpotion.close();
		chat.close();
		actionBar.close();
		bukkit.close();
	}

	@Test
	void handcuffs() {
		service.handcuff(player);

		assertNull(prompts.current(player));
		assertEquals(List.of(true), ended);
	}

	@Test
	void jail() {
		service.jail(player, 1);

		assertNull(prompts.current(player));
		assertEquals(List.of(true), ended);
	}

}
