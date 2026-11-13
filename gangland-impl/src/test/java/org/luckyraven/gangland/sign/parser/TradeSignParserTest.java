package org.luckyraven.gangland.sign.parser;

import org.bukkit.Location;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.file.configuration.Settings;
import org.luckyraven.keystone.sign.SignType;
import org.luckyraven.keystone.sign.model.ParsedSign;
import org.luckyraven.keystone.sign.validation.SignValidationException;
import org.mockito.MockedStatic;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;

/**
 * Characterisation for the one non-import edit the sign switch makes in {@code TradeSignParser} (it now builds
 * keystone's {@code SimpleParsedSign} instead of {@code WeaponParsedSign}): the parsed sign still holds the cleaned
 * content, the price without the money symbol and thousands separators, the amount, and passes the type, location and
 * raw lines through. Green before and after; reads only the {@code ParsedSign} getters.
 */
@DisplayName("TradeSignParser - what a parsed trade sign holds")
class TradeSignParserTest {

	private final SignType        signType = new SignType("glw-buy", "BUY");
	private final TradeSignParser parser   = new TradeSignParser(signType);

	@Test
	@DisplayName("content is the colour-stripped line 2, price loses the symbol and commas, amount is line 4")
	void parse_holdsContentPriceAndAmount() throws SignValidationException {
		String[] lines    = {"glw-buy", "  &astone ", "$1,250.50", "64"};
		Location location = mock(Location.class);

		try (MockedStatic<Settings> settings = mockStatic(Settings.class, CALLS_REAL_METHODS)) {
			settings.when(Settings::getMoneySymbol).thenReturn("$");

			ParsedSign parsed = parser.parse(lines, location);

			assertEquals("stone", parsed.getContent());
			assertEquals(1250.5D, parsed.getPrice(), 0D);
			assertEquals(64, parsed.getAmount());
			assertSame(signType, parsed.getSignType());
			assertSame(location, parsed.getLocation());
			assertArrayEquals(lines, parsed.getRawLines());
		}
	}

	@Test
	@DisplayName("a non-numeric price is a SignValidationException")
	void parse_badPrice_throws() {
		try (MockedStatic<Settings> settings = mockStatic(Settings.class, CALLS_REAL_METHODS)) {
			settings.when(Settings::getMoneySymbol).thenReturn("$");

			assertThrows(SignValidationException.class,
			             () -> parser.parse(new String[]{"glw-buy", "stone", "free", "1"}, mock(Location.class)));
		}
	}

}
