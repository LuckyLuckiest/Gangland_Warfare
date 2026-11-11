package org.luckyraven.gangland.sign;

import org.bukkit.entity.Player;
import org.bukkit.event.block.SignChangeEvent;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.sign.handler.SignHandler;
import org.luckyraven.gangland.sign.listener.SignCreation;
import org.luckyraven.gangland.sign.model.ParsedSign;
import org.luckyraven.gangland.sign.registry.SignFormatRegistry;
import org.luckyraven.gangland.sign.registry.SignTypeDefinition;
import org.luckyraven.gangland.sign.registry.SignTypeRegistry;
import org.luckyraven.gangland.sign.service.SignFormatterService;
import org.luckyraven.gangland.sign.service.SignInformation;
import org.luckyraven.gangland.sign.service.SignInteraction;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * P-SIGN-5: the texts the sign system hard-codes ("Invalid sign type!", "Might be missing something!" and the
 * validator reasons that reach the player through {@code getSignCreationFailed(reason)}) are pinned verbatim as on
 * 0.21.8. Green before and after the keystone-sign switch (the switch repoints imports only).
 */
@DisplayName("Sign messages that are hard-coded in the sign system stay verbatim (P-SIGN-5)")
class SignMessagesVerbatimTest {

	private SignTypeRegistry registry;
	private SignInformation  information;
	private SignInteraction  interaction;
	private Player           player;

	@BeforeEach
	void setUp() {
		registry    = new SignTypeRegistry();
		information = mock(SignInformation.class);
		when(information.getSignCreationFailed(anyString())).thenAnswer(call -> "FAILED[" + call.getArgument(0) + "]");
		interaction = new SignInteraction("glw-", registry, new SignFormatterService(new SignFormatRegistry()),
		                                  information);
		player = mock(Player.class);
		when(player.hasPermission("gangland.sign.create")).thenReturn(true);
	}

	private ParsedSign parsed(SignType type) {
		ParsedSign sign = mock(ParsedSign.class);
		when(sign.getSignType()).thenReturn(type);
		return sign;
	}

	@Test
	@DisplayName("creationFailedAndFallbacks_match0218: an unregistered type tells the player 'Invalid sign type!'")
	void invalidSignTypeFallback() {
		interaction.handlerInteraction(player, parsed(new SignType("glw-ghost", "GHOST")));

		verify(information).sendError(player, "Invalid sign type!");
	}

	@Test
	@DisplayName("a handler that cannot handle and gives no reason tells the player 'Might be missing something!'")
	void missingSomethingFallback() {
		SignType           type       = new SignType("glw-buy", "BUY");
		SignHandler        handler    = mock(SignHandler.class);
		SignTypeDefinition definition = mock(SignTypeDefinition.class);
		when(definition.getSignType()).thenReturn(type);
		when(definition.getHandler()).thenReturn(handler);
		when(handler.canHandle(any(), any())).thenReturn(false);
		when(handler.failureReason(any(), any())).thenReturn(null);
		registry.register(definition);

		interaction.handlerInteraction(player, parsed(type));

		verify(information).sendError(player, "Might be missing something!");
	}

	@Test
	@DisplayName("a handler failure reason reaches the player untouched, not the fallback")
	void handlerReasonWinsOverFallback() {
		SignType           type       = new SignType("glw-buy", "BUY");
		SignHandler        handler    = mock(SignHandler.class);
		SignTypeDefinition definition = mock(SignTypeDefinition.class);
		when(definition.getSignType()).thenReturn(type);
		when(definition.getHandler()).thenReturn(handler);
		when(handler.canHandle(any(), any())).thenReturn(false);
		when(handler.failureReason(any(), any())).thenReturn("because");
		registry.register(definition);

		interaction.handlerInteraction(player, parsed(type));

		verify(information).sendError(player, "because");
		verify(information, never()).sendError(player, "Might be missing something!");
	}

	@Test
	@DisplayName("an unknown header on creation reaches the player as 'Unknown sign type: <line>'")
	void unknownTypeCreationReason() {
		SignChangeEvent event = changeEvent("glw-zzz", "", "", "");

		new SignCreation(interaction, information).onSignCreate(event);

		verify(event).setCancelled(true);
		verify(player).sendMessage("FAILED[Unknown sign type: glw-zzz]");
	}

	@Test
	@DisplayName("a sign with fewer than four lines reaches the player as 'The sign must have 4 lines!'")
	void shortSignCreationReason() {
		SignChangeEvent event = mock(SignChangeEvent.class);
		when(event.getPlayer()).thenReturn(player);
		when(event.getLines()).thenReturn(new String[]{"glw-buy", "stone", "1"});

		new SignCreation(interaction, information).onSignCreate(event);

		verify(event).setCancelled(true);
		verify(player).sendMessage("FAILED[The sign must have 4 lines!]");
	}

	private SignChangeEvent changeEvent(String... lines) {
		SignChangeEvent event = mock(SignChangeEvent.class);
		when(event.getPlayer()).thenReturn(player);
		when(event.getLines()).thenReturn(lines);
		return event;
	}
}
