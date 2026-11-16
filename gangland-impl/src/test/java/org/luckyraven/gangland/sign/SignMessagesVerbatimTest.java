package org.luckyraven.gangland.sign;

import org.bukkit.entity.Player;
import org.bukkit.event.block.SignChangeEvent;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.luckyraven.keystone.sign.SignType;
import org.luckyraven.keystone.sign.handler.SignHandler;
import org.luckyraven.keystone.sign.listener.SignCreation;
import org.luckyraven.keystone.sign.model.ParsedSign;
import org.luckyraven.keystone.sign.registry.SignFormatRegistry;
import org.luckyraven.keystone.sign.registry.SignTypeDefinition;
import org.luckyraven.keystone.sign.registry.SignTypeRegistry;
import org.luckyraven.keystone.sign.service.SignFormatterService;
import org.luckyraven.keystone.sign.service.SignInformation;
import org.luckyraven.keystone.sign.service.SignInteraction;
import org.luckyraven.keystone.sign.validation.AbstractSignValidator;

import java.util.stream.Stream;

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
		registry    = new SignTypeRegistry("Gangland_Warfare");
		information = mock(SignInformation.class);
		when(information.getSignCreationFailed(anyString())).thenAnswer(call -> "FAILED[" + call.getArgument(0) + "]");
		interaction = new SignInteraction("glw-", "gangland.sign.create", "gangland.sign.break", registry, new SignFormatterService(new SignFormatRegistry()),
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

	private static Stream<Arguments> validatorReasons() {
		return Stream.of(Arguments.of(new String[]{"glw-buy", "", "10", "1"}, "Content line cannot be empty (Line 2: '')"),
		                 Arguments.of(new String[]{"glw-buy", "bad", "10", "1"}, "Invalid content: bad (Line 2: 'bad')"),
		                 Arguments.of(new String[]{"glw-buy", "stone", "", "1"}, "Price cannot be empty (Line 3: '')"),
		                 Arguments.of(new String[]{"glw-buy", "stone", "abc", "1"},
		                              "Price must be a valid number (Line 3: 'abc')"),
		                 Arguments.of(new String[]{"glw-buy", "stone", "-5", "1"},
		                              "Price cannot be negative (Line 3: '-5')"),
		                 Arguments.of(new String[]{"glw-buy", "stone", "10", ""}, "Amount cannot be empty (Line 4: '')"),
		                 Arguments.of(new String[]{"glw-buy", "stone", "10", "0"},
		                              "Amount must be positive (Line 4: '0')"),
		                 Arguments.of(new String[]{"glw-buy", "stone", "10", "x"},
		                              "Amount must be a valid integer (Line 4: 'x')"));
	}

	@ParameterizedTest(name = "{1}")
	@MethodSource("validatorReasons")
	@DisplayName("validatorReasonsVerbatim: AbstractSignValidator reasons and the ' (Line N: 'x')' suffix reach the player")
	void validatorReasonsVerbatim(String[] lines, String reason) {
		SignType type = new SignType("glw-buy", "BUY");
		AbstractSignValidator validator = new AbstractSignValidator(type, "$") {
			@Override
			protected boolean isValidContent(String content) {
				return !"bad".equals(content);
			}
		};
		SignTypeDefinition definition = mock(SignTypeDefinition.class);
		when(definition.getSignType()).thenReturn(type);
		when(definition.getSignValidator()).thenReturn(validator);
		registry.register(definition);
		when(information.getMoneySymbol()).thenReturn("$");

		SignChangeEvent event = changeEvent(lines);
		new SignCreation(interaction, information).onSignCreate(event);

		verify(event).setCancelled(true);
		verify(player).sendMessage("FAILED[" + reason + "]");
	}

	private SignChangeEvent changeEvent(String... lines) {
		SignChangeEvent event = mock(SignChangeEvent.class);
		when(event.getPlayer()).thenReturn(player);
		when(event.getLines()).thenReturn(lines);
		return event;
	}
}
