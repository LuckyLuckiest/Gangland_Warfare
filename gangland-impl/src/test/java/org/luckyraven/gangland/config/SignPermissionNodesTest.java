package org.luckyraven.gangland.config;

import org.bukkit.block.Block;
import org.bukkit.block.Sign;
import org.bukkit.entity.Player;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.SignChangeEvent;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.Gangland;
import org.luckyraven.gangland.bootstrap.GanglandContext;
import org.luckyraven.keystone.sign.SignType;
import org.luckyraven.keystone.sign.listener.SignCreation;
import org.luckyraven.keystone.sign.listener.SignProtection;
import org.luckyraven.keystone.sign.registry.SignFormatRegistry;
import org.luckyraven.keystone.sign.registry.SignTypeDefinition;
import org.luckyraven.keystone.sign.registry.SignTypeRegistry;
import org.luckyraven.keystone.sign.service.SignFormatterService;
import org.luckyraven.keystone.sign.service.SignInformation;
import org.luckyraven.keystone.sign.service.SignInteraction;
import org.luckyraven.keystone.permission.PermissionManager;
import org.mockito.ArgumentCaptor;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.atLeast;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * GL-T2 (DESIGN-sign P3/P4): the {@code signInteraction} bean registers exactly the two permission nodes
 * {@code gangland.sign.create} and {@code gangland.sign.break}, and the creation/break listeners enforce exactly
 * those strings (literals on purpose: the constant moves with the sign switch, the node strings must not).
 */
@DisplayName("Sign permission nodes - registered by the signInteraction bean and enforced (GL-T2, P3/P4)")
class SignPermissionNodesTest {

	private static final String CREATE = "gangland.sign.create";
	private static final String BREAK  = "gangland.sign.break";

	private SignTypeRegistry registry;
	private SignInformation  information;
	private SignInteraction  interaction;

	@BeforeEach
	void setUp() {
		registry    = new SignTypeRegistry("Gangland_Warfare");
		information = mock(SignInformation.class);
		when(information.getSignNoPermission()).thenReturn("no create");
		when(information.getSignBreakNoPermission()).thenReturn("no break");
		when(information.getSignCreated()).thenReturn("created");

		SignTypeDefinition buy = mock(SignTypeDefinition.class, org.mockito.Mockito.RETURNS_DEEP_STUBS);
		when(buy.getSignType()).thenReturn(new SignType("glw-buy", "BUY"));
		registry.register(buy);

		GameplayConfig config = new GameplayConfig(mock(Gangland.class), mock(GanglandContext.class));
		interaction = config.signInteraction(registry, new SignFormatterService(new SignFormatRegistry()),
		                                     information, mock(PermissionManager.class));
	}

	@Test
	@DisplayName("beanRegistersExactlyTwoNodes")
	void beanRegistersExactlyTwoNodes() {
		PermissionManager permissionManager = mock(PermissionManager.class);

		new GameplayConfig(mock(Gangland.class), mock(GanglandContext.class))
				.signInteraction(registry, new SignFormatterService(new SignFormatRegistry()), information,
				                 permissionManager);

		ArgumentCaptor<String> nodes = ArgumentCaptor.forClass(String.class);
		verify(permissionManager, atLeast(1)).addPermission(nodes.capture());

		assertEquals(List.of(CREATE, BREAK), nodes.getAllValues());
	}

	@Test
	@DisplayName("creation without the create node is cancelled and getSignNoPermission is sent")
	void creationWithoutNode_cancelledWithMessage() {
		Player player = mock(Player.class);
		when(player.hasPermission(CREATE)).thenReturn(false);
		when(player.hasPermission(BREAK)).thenReturn(true);

		SignChangeEvent event = mock(SignChangeEvent.class);
		when(event.getPlayer()).thenReturn(player);
		when(event.getLines()).thenReturn(new String[]{"glw-buy", "stone", "1", "10"});

		new SignCreation(interaction, information).onSignCreate(event);

		verify(event).setCancelled(true);
		verify(player).sendMessage("no create");
	}

	@Test
	@DisplayName("creation checks the create node, not the break node")
	void creationWithCreateNode_passesTheGate() {
		Player player = mock(Player.class);
		when(player.hasPermission(CREATE)).thenReturn(true);
		when(player.hasPermission(BREAK)).thenReturn(false);

		SignChangeEvent event = mock(SignChangeEvent.class);
		when(event.getPlayer()).thenReturn(player);
		when(event.getLines()).thenReturn(new String[]{"glw-buy", "stone", "1", "10"});

		new SignCreation(interaction, information).onSignCreate(event);

		verify(event, never()).setCancelled(true);
		verify(player).sendMessage("created");
		verify(player, never()).sendMessage("no create");
		verify(player, never()).sendMessage("no break");
	}

	@Test
	@DisplayName("a first line without the glw- prefix is ignored (no permission check, no message)")
	void foreignSign_isIgnored() {
		Player player = mock(Player.class);

		SignChangeEvent event = mock(SignChangeEvent.class);
		when(event.getPlayer()).thenReturn(player);
		when(event.getLines()).thenReturn(new String[]{"hello", "", "", ""});

		new SignCreation(interaction, information).onSignCreate(event);

		verify(event, never()).setCancelled(true);
		verify(player, never()).sendMessage(anyString());
	}

	@Test
	@DisplayName("breaking an identified sign without the break node is cancelled with getSignBreakNoPermission")
	void breakWithoutNode_cancelledWithMessage() {
		Player player = mock(Player.class);
		when(player.hasPermission(BREAK)).thenReturn(false);
		when(player.hasPermission(CREATE)).thenReturn(true);

		BlockBreakEvent event = breakEvent(player, "glw-buy");

		new SignProtection(interaction, information).onSignBreak(event);

		verify(event).setCancelled(true);
		verify(player).sendMessage("no break");
	}

	@Test
	@DisplayName("breaking an identified sign with the break node is allowed")
	void breakWithNode_allowed() {
		Player player = mock(Player.class);
		when(player.hasPermission(BREAK)).thenReturn(true);

		BlockBreakEvent event = breakEvent(player, "glw-buy");

		new SignProtection(interaction, information).onSignBreak(event);

		verify(event, never()).setCancelled(true);
		verify(player, never()).sendMessage(anyString());
	}

	@Test
	@DisplayName("breaking a sign the registry does not know is never gated")
	void breakUnknownSign_notGated() {
		Player player = mock(Player.class);
		when(player.hasPermission(BREAK)).thenReturn(false);

		BlockBreakEvent event = breakEvent(player, "some other sign");

		new SignProtection(interaction, information).onSignBreak(event);

		verify(event, never()).setCancelled(true);
	}

	private static BlockBreakEvent breakEvent(Player player, String firstLine) {
		Sign sign = mock(Sign.class);
		when(sign.getLines()).thenReturn(new String[]{firstLine, "stone", "1", "10"});

		Block block = mock(Block.class);
		when(block.getState()).thenReturn(sign);

		BlockBreakEvent event = mock(BlockBreakEvent.class);
		when(event.getBlock()).thenReturn(block);
		when(event.getPlayer()).thenReturn(player);
		return event;
	}
}
