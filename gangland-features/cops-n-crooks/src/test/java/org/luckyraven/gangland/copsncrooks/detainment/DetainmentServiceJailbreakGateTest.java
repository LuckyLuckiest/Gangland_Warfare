package org.luckyraven.gangland.copsncrooks.detainment;

import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.copsncrooks.detainment.message.DetainmentMessageContract;
import org.luckyraven.gangland.copsncrooks.jail.JailRegistry;
import org.luckyraven.gangland.copsncrooks.jail.JailService;
import org.luckyraven.gangland.copsncrooks.support.FakeRepository;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

/**
 * The two jailbreak seams of {@link DetainmentService}, modelled on {@code setQuarryDig}: deny until
 * {@code JailModuleConfig} installs a predicate, then delegate to it.
 */
@DisplayName("DetainmentService - smuggle and jailbreak-wall predicates")
class DetainmentServiceJailbreakGateTest {

	private DetainmentService service;
	private Player            player;

	@BeforeEach
	void setUp() {
		service = new DetainmentService(mock(JavaPlugin.class),
		                                new DetainmentRegistry(new FakeRepository<>(), new JailRegistry()),
		                                mock(JailService.class), new JailRegistry(),
		                                mock(DetainmentMessageContract.class), "gangland");
		player  = mock(Player.class);
	}

	@Test
	@DisplayName("a fresh service denies smuggling and the wall until the predicates are installed")
	void freshServiceDenies() {
		assertFalse(service.canSmuggle(player, mock(ItemStack.class)));
		assertFalse(service.canJailbreakWall(player, mock(Block.class)));
	}

	@Test
	@DisplayName("canSmuggle delegates to the installed predicate")
	void smuggleDelegates() {
		ItemStack pick  = mock(ItemStack.class);
		ItemStack bread = mock(ItemStack.class);
		service.setSmuggle((p, item) -> p == player && item == pick);

		assertTrue(service.canSmuggle(player, pick));
		assertFalse(service.canSmuggle(player, bread));
		assertFalse(service.canSmuggle(mock(Player.class), pick));
	}

	@Test
	@DisplayName("canJailbreakWall delegates to the installed predicate")
	void wallDelegates() {
		Block wall  = mock(Block.class);
		Block other = mock(Block.class);
		service.setJailbreakWall((p, block) -> p == player && block == wall);

		assertTrue(service.canJailbreakWall(player, wall));
		assertFalse(service.canJailbreakWall(player, other));
	}
}
