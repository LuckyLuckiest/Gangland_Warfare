package org.luckyraven.gangland.copsncrooks.detainment;

import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.copsncrooks.detainment.message.DetainmentMessageContract;
import org.luckyraven.gangland.copsncrooks.jail.JailRegistry;
import org.luckyraven.gangland.copsncrooks.jail.JailService;
import org.luckyraven.gangland.copsncrooks.support.FakeRepository;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.Mockito.mock;

@DisplayName("DetainmentService - quarry dig predicate defaults")
class DetainmentServiceTest {

	@Test
	@DisplayName("a fresh service denies every quarry dig until JailModuleConfig installs the predicate")
	void freshServiceDeniesQuarryDig() {
		DetainmentService service = new DetainmentService(mock(JavaPlugin.class),
		                                                  new DetainmentRegistry(new FakeRepository<>(), new JailRegistry()),
		                                                  mock(JailService.class), new JailRegistry(),
		                                                  mock(DetainmentMessageContract.class), "gangland");

		assertFalse(service.canDigQuarry(mock(Player.class), mock(Block.class)));
	}

}
