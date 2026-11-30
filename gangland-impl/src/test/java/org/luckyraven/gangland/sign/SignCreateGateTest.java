package org.luckyraven.gangland.sign;

import org.bukkit.entity.Player;
import org.bukkit.event.block.SignChangeEvent;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.luckyraven.gangland.Gangland;
import org.luckyraven.gangland.bootstrap.GanglandContext;
import org.luckyraven.gangland.config.GameplayConfig;
import org.luckyraven.keystone.sign.SignType;
import org.luckyraven.keystone.sign.listener.SignCreation;
import org.luckyraven.keystone.sign.registry.SignFormatRegistry;
import org.luckyraven.keystone.sign.registry.SignTypeDefinition;
import org.luckyraven.keystone.sign.registry.SignTypeRegistry;
import org.luckyraven.keystone.sign.service.SignFormatterService;
import org.luckyraven.keystone.sign.service.SignInformation;
import org.luckyraven.keystone.sign.service.SignInteraction;
import org.luckyraven.keystone.permission.PermissionManager;

import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * KS-SG-03 (council C-62): on 0.21.8 a hand-written {@code [BUY]}, {@code BUY} or {@code [glw-buy]} first line skips
 * the create gate (the old listener returns early on a missing {@code glw-} prefix) yet the shop works on click. The
 * keystone-sign listener gates every header the registry resolves, so a player without {@code gangland.sign.create}
 * is cancelled for all three spellings. A header nobody registered stays ignored. Red at base, green after the sign
 * switch. Written on today's imports; the switch repoints imports and the registry constructor only.
 */
@DisplayName("Sign create gate - unprefixed registered headers are gated too (KS-SG-03, C-62)")
class SignCreateGateTest {

	private static final String CREATE = "gangland.sign.create";

	private SignInformation information;
	private SignCreation    listener;

	@BeforeEach
	void setUp() {
		SignTypeRegistry registry = new SignTypeRegistry("Gangland_Warfare");
		information = mock(SignInformation.class);
		when(information.getSignNoPermission()).thenReturn("no create");
		when(information.getSignBreakNoPermission()).thenReturn("no break");
		when(information.getSignCreated()).thenReturn("created");

		SignTypeDefinition buy = mock(SignTypeDefinition.class, RETURNS_DEEP_STUBS);
		when(buy.getSignType()).thenReturn(new SignType("glw-buy", "BUY"));
		registry.register(buy);

		SignInteraction interaction = new GameplayConfig(mock(Gangland.class), mock(GanglandContext.class))
				.signInteraction(registry, new SignFormatterService(new SignFormatRegistry()), information,
				                 mock(PermissionManager.class));

		listener = new SignCreation(interaction, information);
	}

	@ParameterizedTest(name = "[{index}] header \"{0}\" without the create node is cancelled with the message")
	@ValueSource(strings = {"[BUY]", "BUY", "[glw-buy]"})
	@DisplayName("a registered header spelled without the glw- prefix is cancelled when the player lacks the node")
	void unprefixedRegisteredHeader_withoutNode_isCancelled(String header) {
		Player player = mock(Player.class);
		when(player.hasPermission(CREATE)).thenReturn(false);

		SignChangeEvent event = mock(SignChangeEvent.class);
		when(event.getPlayer()).thenReturn(player);
		when(event.getLines()).thenReturn(new String[]{header, "stone", "64", "10"});

		listener.onSignCreate(event);

		verify(event).setCancelled(true);
		verify(player).sendMessage("no create");
		verify(event, never()).setLine(anyInt(), anyString());
	}

	@Test
	@DisplayName("guard: a header nobody registered is ignored (no gate, no message)")
	void unregisteredHeader_isIgnored() {
		Player player = mock(Player.class);
		when(player.hasPermission(CREATE)).thenReturn(false);

		SignChangeEvent event = mock(SignChangeEvent.class);
		when(event.getPlayer()).thenReturn(player);
		when(event.getLines()).thenReturn(new String[]{"[hello]", "stone", "64", "10"});

		listener.onSignCreate(event);

		verify(event, never()).setCancelled(true);
		verify(player, never()).sendMessage(anyString());
	}

}
