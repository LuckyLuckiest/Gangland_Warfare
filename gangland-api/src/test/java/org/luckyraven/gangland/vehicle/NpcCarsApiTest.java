package org.luckyraven.gangland.vehicle;

import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.Type;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Pins the api surface (P-CAR-12, DESIGN-police-cars section 3; {@code factsOf} since 3.2): an interface of exactly six
 * methods over Bukkit, JDK and its own package's types, so no gadget or Keystone type leaks into gangland-api.
 */
@DisplayName("NpcCars - the api 3.2 surface")
class NpcCarsApiTest {

	private static Method method(String name, Class<?>... params) throws NoSuchMethodException {
		return NpcCars.class.getMethod(name, params);
	}

	@Test
	@DisplayName("NpcCars is a public interface in org.luckyraven.gangland.vehicle")
	void isPublicInterface() {
		assertTrue(NpcCars.class.isInterface());
		assertTrue(Modifier.isPublic(NpcCars.class.getModifiers()));
		assertEquals("org.luckyraven.gangland.vehicle", NpcCars.class.getPackageName());
	}

	@Test
	@DisplayName("sevenMethodsExactly: spawn, seat, steer, park, remove, factsOf, putOut with the designed signatures")
	void sevenMethodsExactly() throws NoSuchMethodException {
		Set<String> names = Arrays.stream(NpcCars.class.getDeclaredMethods()).map(Method::getName)
		                          .collect(Collectors.toSet());
		assertEquals(Set.of("spawn", "seat", "steer", "park", "remove", "factsOf", "putOut"), names, "declared method names");
		assertEquals(7, NpcCars.class.getDeclaredMethods().length, "no overloads");

		Method spawn = method("spawn", String.class, Location.class, UUID.class);
		assertEquals("java.util.Optional<org.bukkit.entity.Entity>", spawn.getGenericReturnType().getTypeName());
		assertEquals(boolean.class, method("seat", Entity.class, LivingEntity.class).getReturnType());
		Method steer = method("steer", Entity.class, boolean.class, List.class);
		assertEquals(void.class, steer.getReturnType());
		assertEquals("java.util.List<org.bukkit.Location>", steer.getGenericParameterTypes()[2].getTypeName());
		assertEquals(void.class, method("park", Entity.class).getReturnType());
		assertEquals(void.class, method("remove", Entity.class).getReturnType());
		assertEquals("java.util.Optional<org.luckyraven.gangland.vehicle.CarFacts>",
		             method("factsOf", Entity.class).getGenericReturnType().getTypeName());
	}

	@Test
	@DisplayName("every method is abstract (no default behaviour in the api)")
	void methodsAreAbstract() {
		assertEquals(7, NpcCars.class.getDeclaredMethods().length, "the interface declares its seven methods");
		for (Method m : NpcCars.class.getDeclaredMethods()) {
			assertTrue(Modifier.isAbstract(m.getModifiers()), m.getName());
		}
	}

	@Test
	@DisplayName("ownBukkitAndJdkTypesOnly: no gadget or Keystone type in any signature")
	void ownBukkitAndJdkTypesOnly() {
		Method[] methods = NpcCars.class.getDeclaredMethods();
		assertFalse(methods.length == 0, "the interface declares methods");
		for (Method m : methods) {
			String all = m.getGenericReturnType().getTypeName() + ","
			             + Arrays.stream(m.getGenericParameterTypes()).map(Type::getTypeName)
			                     .collect(Collectors.joining(","));
			for (String type : all.split("[<>, ]+")) {
				if (type.isEmpty()) {
					continue;
				}
				assertTrue(type.startsWith("java.") || type.startsWith("org.bukkit.") || type.equals("void")
				           || type.equals("boolean") || type.equals(CarFacts.class.getName()), m.getName() + " leaks " + type);
			}
		}
	}

	@Test
	@DisplayName("CarFacts: a car with no color name has an empty one, never null")
	void carFacts_noNulls() {
		assertEquals(new CarFacts("sports_car", "", ""), new CarFacts("sports_car", null, null));
	}
}
