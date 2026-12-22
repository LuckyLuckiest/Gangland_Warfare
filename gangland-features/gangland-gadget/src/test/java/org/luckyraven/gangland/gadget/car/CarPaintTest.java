package org.luckyraven.gangland.gadget.car;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.inventory.ItemFactory;
import org.bukkit.inventory.meta.ItemMeta;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.core.testsupport.BukkitRegistryFixture;
import org.luckyraven.keystone.testkit.BukkitStatics;
import org.mockito.ArgumentCaptor;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** The stored text of a car's own paint, the name rule for several slots, and the item's color line. */
@DisplayName("CarPaint - a car's own paint and color name")
class CarPaintTest {

	@BeforeAll
	static void bootstrap() {
		BukkitRegistryFixture.install();
	}

	@Test
	@DisplayName("no text or blank text is the factory paint; a blank name is none")
	void of_blankIsNone() {
		assertSame(CarPaint.NONE, CarPaint.of(null, "blue"));
		assertSame(CarPaint.NONE, CarPaint.of(" ", null));
		assertNull(CarPaint.of("Body=BLUE_CONCRETE", "").colorName());
	}

	@Test
	@DisplayName("a material that does not exist, an entry without one and garbage are skipped, and the text is kept")
	void materials_skipsWhatItCannotUse() {
		CarPaint paint = CarPaint.of("Body=NO_SUCH_THING,Doors=WHITE_CONCRETE,,Roof,=AIR,Trim=,Hood=AIR", "blue");

		assertEquals(Map.of("Doors", Material.WHITE_CONCRETE), paint.materials());
		CarPaint again = paint.with("Doors", Material.RED_CONCRETE, "red");
		assertEquals(Map.of("Doors", Material.RED_CONCRETE), again.materials());
		assertEquals("Body=NO_SUCH_THING", again.slots().split(",")[0]);
	}

	@Test
	@DisplayName("the color name is the Body's when that is painted, else the first painted slot's")
	void with_colorName() {
		CarPaint doors = CarPaint.NONE.with("Doors", Material.WHITE_CONCRETE, "white");
		assertEquals(new CarPaint("Doors=WHITE_CONCRETE", "white"), doors);

		assertEquals("white", doors.with("Trim", Material.RED_CONCRETE, "red").colorName(), "the first slot names it");

		CarPaint body = doors.with("Body", Material.BLUE_CONCRETE, "blue");
		assertEquals(new CarPaint("Doors=WHITE_CONCRETE,Body=BLUE_CONCRETE", "blue"), body);
		assertEquals("blue", body.with("Doors", Material.BLACK_CONCRETE, "black").colorName(), "the body names it");
	}

	@Test
	@DisplayName("the item's last lore line is its color: the car's own, else the type's; no word or no line, none")
	void item_loreShowsTheColor() {
		CarPaint blue = new CarPaint("Body=BLUE_CONCRETE", "blue");

		assertEquals(List.of("Fast", "Color: blue"), lore("red", "Color: %color%", blue));
		assertEquals(List.of("Fast", "Color: red"), lore("red", "Color: %color%", CarPaint.NONE));
		assertEquals(List.of("Fast"), lore(null, "Color: %color%", CarPaint.NONE));
		assertEquals(List.of("Fast"), lore("red", "", blue));
	}

	@Test
	@DisplayName("one lore line, before the color, says a tyre is flat; whole tyres or an empty line, none")
	void item_loreShowsTheFlatTyre() {
		CarTyres flat = CarTyres.of(0.5, List.of("Front_Tyre_Left", "Rear_Tyre_Left"));

		assertEquals(List.of("Fast", "Flat tyre", "Color: red"),
		             lore("red", "Color: %color%", CarPaint.NONE, "Flat tyre", flat));
		assertEquals(List.of("Fast"), lore(null, "", CarPaint.NONE, "Flat tyre", CarTyres.WHOLE));
		assertEquals(List.of("Fast"), lore(null, "", CarPaint.NONE, "", flat));
	}

	private static List<String> lore(String typeColor, String line, CarPaint own) {
		return lore(typeColor, line, own, "Flat tyre", CarTyres.WHOLE);
	}

	private static List<String> lore(String typeColor, String line, CarPaint own, String flatLine, CarTyres tyres) {
		try (BukkitStatics bukkit = BukkitStatics.install()) {
			ItemFactory factory = mock(ItemFactory.class);
			ItemMeta    meta    = mock(ItemMeta.class);
			when(factory.getItemMeta(any(Material.class))).thenReturn(meta);
			bukkit.statics().when(Bukkit::getItemFactory).thenReturn(factory);

			Car.builder().carId("sports_car").displayName("Car").itemMaterial(Material.MINECART).lore(List.of("Fast"))
			   .colorName(typeColor).colorLine(() -> line).flatTyreLine(() -> flatLine).build()
			   .buildItem(null, own, tyres);

			@SuppressWarnings("unchecked")
			ArgumentCaptor<List<String>> lore = ArgumentCaptor.forClass(List.class);
			verify(meta, atLeastOnce()).setLore(lore.capture());
			return lore.getValue();
		}
	}
}
