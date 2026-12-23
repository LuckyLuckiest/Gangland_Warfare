package org.luckyraven.gangland.copsncrooks.wanted.disguise;

import org.bukkit.Color;
import org.bukkit.Material;
import org.bukkit.entity.Boat;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Horse;
import org.bukkit.entity.Mule;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.copsncrooks.npc.police.config.DisguiseSettings;
import org.luckyraven.gangland.copsncrooks.wanted.disguise.DisguiseFixtures.Wearer;
import org.luckyraven.gangland.copsncrooks.wanted.disguise.SuspectDescription.Vehicle;
import org.luckyraven.gangland.vehicle.CarFacts;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** P-DIS-1 / P-DIS-2 / P-DIS-3: describing a player, comparing two looks, and the words the radio speaks. */
@DisplayName("SuspectDescriptions - describe, match and format")
class SuspectDescriptionsTest {

	private static final CarFacts RED_CAR = new CarFacts("sports_car", "Sports Car", "red");

	private Wearer wearer;

	@BeforeEach
	void setUp() {
		wearer = new Wearer();
	}

	private SuspectDescriptions descriptions() {
		return DisguiseFixtures.descriptions(wearer, DisguiseSettings.DEFAULT);
	}

	private SuspectDescriptions withCars(Map<Entity, CarFacts> cars) {
		return DisguiseFixtures.descriptions(wearer, DisguiseSettings.DEFAULT, cars);
	}

	@Test
	@DisplayName("a configured mask material makes a masked suspect in that mask")
	void maskMakesAMaskedSuspect() {
		wearer.helmet(Material.CARVED_PUMPKIN).leatherChest(Color.RED).inCar(false);

		SuspectDescription d = descriptions().describe(wearer.player);

		assertTrue(d.masked());
		assertEquals("carved pumpkin", d.head());
		assertTrue(descriptions().format(d).startsWith("masked in a carved pumpkin"), descriptions().format(d));
	}

	@Test
	@DisplayName("the masked line reads: masked in a carved pumpkin, wearing red jacket, on foot")
	void maskedLine() {
		wearer.helmet(Material.CARVED_PUMPKIN).leatherChest(Color.RED);

		assertEquals("masked in a carved pumpkin, wearing red jacket, on foot",
		             descriptions().format(descriptions().describe(wearer.player)));
	}

	@Test
	@DisplayName("a Bartizan wearable listed in Mask_Wearables is a mask named after its key")
	void maskWearableKey() {
		wearer.helmet(Material.LEATHER_HELMET, "black_mask");
		DisguiseSettings settings = new DisguiseSettings(true, List.of(), List.of("black_mask"), List.of(), 2, 2);

		SuspectDescription d = DisguiseFixtures.descriptions(wearer, settings).describe(wearer.player);

		assertTrue(d.masked());
		assertEquals("black mask", d.head());
	}

	@Test
	@DisplayName("a Bartizan wearable key names its piece on every slot; an unlisted one is a hat, not a mask")
	void wearableKeyNamesEveryPiece() {
		wearer.chest(Material.IRON_CHESTPLATE, "police_vest");
		assertEquals("police vest", descriptions().describe(wearer.player).chest());

		wearer.helmet(Material.LEATHER_HELMET, "black_mask");
		SuspectDescription d = descriptions().describe(wearer.player);

		assertFalse(d.masked());
		assertEquals("black mask", d.head());
		assertTrue(descriptions().format(d).startsWith("wearing black mask"), descriptions().format(d));
	}

	@Test
	@DisplayName("an ordinary helmet is the head text but never a mask")
	void ordinaryHelmetIsNotMasked() {
		wearer.helmet(Material.IRON_HELMET);

		SuspectDescription d = descriptions().describe(wearer.player);

		assertFalse(d.masked());
		assertEquals("iron helmet", d.head());
	}

	@Test
	@DisplayName("nothing on the head is an empty head and not masked")
	void bareHead() {
		SuspectDescription d = descriptions().describe(wearer.player);

		assertEquals("", d.head());
		assertFalse(d.masked());
	}

	@Test
	@DisplayName("a red leather chestplate is a red jacket; a blue one a blue jacket (nearest dye colour)")
	void leatherChestColourNamed() {
		wearer.leatherChest(Color.RED);
		assertEquals("red jacket", descriptions().describe(wearer.player).chest());

		wearer.leatherChest(Color.fromRGB(20, 20, 250));
		assertEquals("blue jacket", descriptions().describe(wearer.player).chest());
	}

	@Test
	@DisplayName("a non-leather chest piece is its material; no chest piece is empty")
	void chestMaterialAndNone() {
		wearer.chest(Material.IRON_CHESTPLATE);
		assertEquals("iron chestplate", descriptions().describe(wearer.player).chest());

		wearer.chest(null);
		assertEquals("", descriptions().describe(wearer.player).chest());
	}

	@Test
	@DisplayName("a suspect wearing nothing is in plain clothes")
	void plainClothesLine() {
		assertEquals("in plain clothes, on foot", descriptions().format(descriptions().describe(wearer.player)));
	}

	@Test
	@DisplayName("only a weapon is described: a sword is, cobblestone, air and null are not")
	void onlyAWeaponIsArmed() {
		wearer.hand(Material.DIAMOND_SWORD);
		SuspectDescription armed = descriptions().describe(wearer.player);
		assertEquals("diamond sword", armed.weapon());
		assertTrue(descriptions().format(armed).contains("armed with diamond sword"), descriptions().format(armed));

		wearer.hand(Material.COBBLESTONE);
		assertEquals("", descriptions().describe(wearer.player).weapon());

		wearer.hand(Material.AIR);
		assertEquals("", descriptions().describe(wearer.player).weapon());

		wearer.hand(null);
		SuspectDescription bare = descriptions().describe(wearer.player);
		assertEquals("", bare.weapon());
		assertFalse(descriptions().format(bare).contains("armed"), descriptions().format(bare));
	}

	@Test
	@DisplayName("a Bartizan weapon is named by its clean display name")
	void bartizanWeaponByCleanName() {
		WearableKeys named = new WearableKeys() {
			@Override
			public String keyOf(ItemStack item) {
				return null;
			}

			@Override
			public String weaponNameOf(ItemStack item) {
				return item == null ? null : "AK-47";
			}
		};
		wearer.hand(Material.STICK);

		SuspectDescriptions subject = new SuspectDescriptions(() -> DisguiseSettings.DEFAULT, named,
		                                                      DisguiseFixtures.words());
		SuspectDescription  d       = subject.describe(wearer.player);

		assertEquals("AK-47", d.weapon());
		assertTrue(subject.format(d).contains("armed with AK-47"), subject.format(d));
	}

	@Test
	@DisplayName("legs and boots are described: dyed leather leggings by colour, others by material")
	void legsAndBootsDescribed() {
		wearer.leatherLegs(Color.RED).boots(Material.IRON_BOOTS);

		SuspectDescription d = descriptions().describe(wearer.player);

		assertEquals("red leather leggings", d.legs());
		assertEquals("iron boots", d.feet());
	}

	@Test
	@DisplayName("every worn piece and the weapon are in the line: wearing helmet, jacket, leggings, boots, armed with")
	void fullDetailLine() {
		wearer.helmet(Material.DIAMOND_HELMET).leatherChest(Color.RED).legs(Material.IRON_LEGGINGS)
		      .boots(Material.IRON_BOOTS).hand(Material.DIAMOND_SWORD);

		assertEquals("wearing diamond helmet, red jacket, iron leggings, iron boots, armed with diamond sword, on foot",
		             descriptions().format(descriptions().describe(wearer.player)));
	}

	private String spoken(SuspectDescriptions subject) {
		return subject.format(subject.describe(wearer.player));
	}

	@Test
	@DisplayName("without the gadget module any vehicle, a horse too, is in a car, and changing it is no change")
	void noGadgetModule() {
		wearer.inCar(true);
		SuspectDescription inOne = descriptions().describe(wearer.player);
		assertEquals("in plain clothes, in a car", spoken(descriptions()));

		wearer.riding(mock(Horse.class));
		assertEquals("in plain clothes, in a car", spoken(descriptions()));
		assertTrue(descriptions().matches(wearer.player, inOne, 1), "a vehicle is a vehicle");
	}

	@Test
	@DisplayName("a gadget car is named by color and type: in a red Sports Car")
	void gadgetCarIsNamed() {
		Entity car = mock(Entity.class);
		wearer.riding(car);

		assertEquals("in plain clothes, in a red Sports Car", spoken(withCars(Map.of(car, RED_CAR))));
		assertEquals("in plain clothes, in a Sports Car",
		             spoken(withCars(Map.of(car, new CarFacts("sports_car", "Sports Car", "")))));
		assertEquals("in plain clothes, in a Black Sports Car",
		             spoken(withCars(Map.of(car, new CarFacts("sports_car_black", "Black Sports Car", "black")))),
		             "a color the name already says is not said twice");
		assertEquals("in plain clothes, in a car", spoken(withCars(Map.of(car, new CarFacts("blank", " ", "red")))),
		             "a car with no name");
	}

	@Test
	@DisplayName("R4: the color is left out only when it is a whole word of the car's name")
	void colorInsideAnotherWordIsSaid() {
		Entity car = mock(Entity.class);
		wearer.riding(car);
		Map<CarFacts, String> named = Map.of(
				new CarFacts("a", "Armored Van", "red"), "red Armored Van",
				new CarFacts("a", "RED Van", "red"), "RED Van",
				new CarFacts("a", "Van (red)", "Red"), "Van (red)",
				new CarFacts("a", "Dark Blue Van", "dark blue"), "Dark Blue Van",
				new CarFacts("a", "Camión Añil", "añil"), "Camión Añil",
				new CarFacts("a", "Grisáceo", "gris"), "gris Grisáceo");

		named.forEach((facts, text) -> assertEquals(text, withCars(Map.of(car, facts)).vehicleName(wearer.player)));
	}

	@Test
	@DisplayName("0.24.0: the vehicle as a noun: red Sports Car; vehicle for anything that is not a named gadget car, and on foot")
	void vehicleName() {
		Entity car = mock(Entity.class);
		assertEquals("vehicle", withCars(Map.of(car, RED_CAR)).vehicleName(wearer.player), "on foot");
		wearer.riding(car);

		assertEquals("red Sports Car", withCars(Map.of(car, RED_CAR)).vehicleName(wearer.player));
		assertEquals("Black Sports Car", withCars(Map.of(car, new CarFacts("a", "Black Sports Car", "black")))
				.vehicleName(wearer.player));
		assertEquals("Sports Car", withCars(Map.of(car, new CarFacts("a", "Sports Car", ""))).vehicleName(wearer.player));
		assertEquals("vehicle", withCars(Map.of(car, new CarFacts("a", " ", "red"))).vehicleName(wearer.player));
		assertEquals("vehicle", withCars(Map.of()).vehicleName(wearer.player), "a vehicle of no type");
		assertEquals("vehicle", descriptions().vehicleName(wearer.player), "no gadget module");
	}

	@Test
	@DisplayName("a horse is on a horse, a mule too; any other vehicle is in a vehicle")
	void horseAndOtherVehicle() {
		SuspectDescriptions subject = withCars(Map.of());

		wearer.riding(mock(Horse.class));
		assertEquals("in plain clothes, on a horse", spoken(subject));
		wearer.riding(mock(Mule.class));
		assertEquals("in plain clothes, on a horse", spoken(subject));
		wearer.riding(mock(Boat.class));
		assertEquals("in plain clothes, in a vehicle", spoken(subject));
	}

	@Test
	@DisplayName("the vehicle is one piece: foot, car, horse and other differ, and so do two cars of another type or color")
	void vehicleIsOneComparedPiece() {
		Entity red      = mock(Entity.class);
		Entity sameCar  = mock(Entity.class);
		Entity blue     = mock(Entity.class);
		Entity sedan    = mock(Entity.class);
		Entity horse    = mock(Horse.class);
		Entity boat     = mock(Boat.class);
		SuspectDescriptions subject = withCars(Map.of(
				red, RED_CAR,
				sameCar, new CarFacts("sports_car", "Renamed Car", "red"),
				blue, new CarFacts("sports_car", "Sports Car", "blue"),
				sedan, new CarFacts("sedan", "Sedan", "red")));
		SuspectDescription inRed = subject.describe(wearer.riding(red).player);

		assertTrue(subject.matches(wearer.riding(sameCar).player, inRed, 1), "same type and color, another name");
		for (Entity other : new Entity[]{ blue, sedan, horse, boat, null }) {
			wearer.riding(other);
			assertFalse(subject.matches(wearer.player, inRed, 1), "a change: " + other);
			assertTrue(subject.matches(wearer.player, inRed, 2), "only one change: " + other);
		}

		SuspectDescription onHorse = subject.describe(wearer.riding(horse).player);
		assertFalse(subject.matches(wearer.riding(boat).player, onHorse, 1), "horse to boat");
		assertTrue(subject.matches(wearer.riding(mock(Horse.class)).player, onHorse, 1), "horse to horse");
	}

	@Test
	@DisplayName("COMPARED_PIECES is what a player can change at most: everything but the weapon")
	void comparedPieces() {
		SuspectDescriptions subject = withCars(Map.of());
		SuspectDescription  stored  = subject.describe(wearer.player);

		wearer.helmet(Material.IRON_HELMET).chest(Material.IRON_CHESTPLATE).legs(Material.IRON_LEGGINGS)
		      .boots(Material.IRON_BOOTS).hand(Material.DIAMOND_SWORD).riding(mock(Horse.class));

		assertFalse(subject.matches(wearer.player, stored, SuspectDescriptions.COMPARED_PIECES));
		assertTrue(subject.matches(wearer.player, stored, SuspectDescriptions.COMPARED_PIECES + 1));
	}

	@Test
	@DisplayName("one change (the head) is still a match; two changes (head and chest) shake them")
	void twoChangesShakeThem() {
		SuspectDescription stored = new SuspectDescription("carved pumpkin", "red jacket", "", "", "", Vehicle.ON_FOOT, true);

		wearer.helmet(null).leatherChest(Color.RED).inCar(false);
		assertTrue(descriptions().matches(wearer.player, stored, 2), "only the head changed");

		wearer.leatherChest(Color.fromRGB(20, 20, 250));
		assertFalse(descriptions().matches(wearer.player, stored, 2), "head and chest changed");
	}

	@Test
	@DisplayName("legs and boots count as changes: leggings alone is one, leggings and boots are two")
	void legsAndBootsCountAsChanges() {
		SuspectDescription stored = new SuspectDescription("", "red jacket", "iron leggings", "iron boots", "",
		                                                   Vehicle.ON_FOOT, false);
		wearer.leatherChest(Color.RED).legs(Material.IRON_LEGGINGS).boots(Material.IRON_BOOTS);
		assertTrue(descriptions().matches(wearer.player, stored, 2), "nothing changed");

		wearer.legs(Material.DIAMOND_LEGGINGS);
		assertTrue(descriptions().matches(wearer.player, stored, 2), "the leggings alone are one change");

		wearer.boots(Material.DIAMOND_BOOTS);
		assertFalse(descriptions().matches(wearer.player, stored, 2), "leggings and boots are two changes");
	}

	@Test
	@DisplayName("Changes_Needed 1: any one change shakes them, but the held weapon never counts")
	void changesNeededOneAndWeaponIgnored() {
		SuspectDescription stored = new SuspectDescription("", "red jacket", "", "", "pistol", Vehicle.ON_FOOT, false);

		wearer.leatherChest(Color.RED).hand(Material.DIAMOND_SWORD);
		assertTrue(descriptions().matches(wearer.player, stored, 1), "weapon differs but is descriptive only");

		wearer.inCar(true);
		assertFalse(descriptions().matches(wearer.player, stored, 1), "a different vehicle is a change");
	}

	@Test
	@DisplayName("store, latest and clear keep the newest description per player")
	void storeLatestClear() {
		SuspectDescriptions store  = descriptions();
		SuspectDescription  first  = new SuspectDescription("", "red jacket", "", "", "", Vehicle.ON_FOOT, false);
		SuspectDescription  second = new SuspectDescription("", "blue jacket", "", "", "", Vehicle.ON_FOOT, false);

		assertNull(store.latest(wearer.id));
		store.store(wearer.id, first);
		store.store(wearer.id, second);
		assertEquals(second, store.latest(wearer.id));

		store.clear(wearer.id);
		assertNull(store.latest(wearer.id));
	}

	@Test
	@DisplayName("format honours the configured Suspect.Wearing template")
	void formatHonoursTemplate() {
		org.luckyraven.gangland.copsncrooks.wanted.WantedMessages messages = DisguiseFixtures.words();
		when(messages.format(org.mockito.ArgumentMatchers.eq(
				org.luckyraven.gangland.copsncrooks.wanted.WantedMessages.Key.SUSPECT_WEARING),
		                     org.mockito.ArgumentMatchers.anyMap())).thenReturn("TEMPLATE");
		SuspectDescriptions subject = new SuspectDescriptions(() -> DisguiseSettings.DEFAULT, item -> null, messages);

		assertTrue(subject.format(new SuspectDescription("", "red jacket", "", "", "", Vehicle.ON_FOOT, false))
		                  .contains("TEMPLATE"));
	}

	@Test
	@DisplayName("T-353: an AIR helmet slot is empty, not an item named air")
	void airHelmetIsEmpty() {
		wearer.helmet(Material.AIR);

		assertEquals("", descriptions().describe(wearer.player).head());
	}

	@Test
	@DisplayName("T-353: an AIR chest slot is empty, so the radio never says air")
	void airChestIsEmpty() {
		wearer.chest(Material.AIR);

		SuspectDescription d = descriptions().describe(wearer.player);

		assertEquals("", d.chest());
		assertFalse(descriptions().format(d).contains("air"), descriptions().format(d));
	}
}
