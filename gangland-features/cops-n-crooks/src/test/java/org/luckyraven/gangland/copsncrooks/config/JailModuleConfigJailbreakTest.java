package org.luckyraven.gangland.copsncrooks.config;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.copsncrooks.detainment.DetainmentService;
import org.luckyraven.gangland.copsncrooks.detainment.paperwork.PaperworkView;
import org.luckyraven.gangland.copsncrooks.jail.JailConfigLoader;
import org.luckyraven.gangland.copsncrooks.jail.JailRegistry;
import org.luckyraven.gangland.copsncrooks.jail.JailTestSupport;
import org.luckyraven.gangland.copsncrooks.jail.breakout.JailbreakService;
import org.luckyraven.gangland.copsncrooks.jail.commissary.CommissaryView;
import org.luckyraven.gangland.copsncrooks.jail.volume.JailVolumes;
import org.luckyraven.gangland.item.unique.UniqueItemUtil;
import org.luckyraven.keystone.bean.autowire.DependencyContainer;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;

import java.util.UUID;
import java.util.function.BiPredicate;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * The jailbreak lane's appended wiring in {@link JailModuleConfig}: the {@code JailbreakService} bean and the two
 * predicates {@code installJail} hands to {@link DetainmentService}. (The existing wiring tests stay in
 * {@code JailModuleConfigTest}.)
 */
@DisplayName("JailModuleConfig - jailbreak bean and seams")
class JailModuleConfigJailbreakTest {

	@Test
	@DisplayName("jailbreakService is built and reads the settings live from the loader")
	void jailbreakServiceBean() {
		JailConfigLoader loader = mock(JailConfigLoader.class);
		when(loader.get()).thenReturn(JailTestSupport.shipped());
		JailTestSupport support = new JailTestSupport();
		support.regions.create("jail-1-cells", support.at(0, 60, 0), support.at(10, 70, 10), "jail_cells");
		JailRegistry jails = new JailRegistry();
		jails.setJailLocation(1, support.at(5, 64, 5), 4);
		UUID inmate = UUID.randomUUID();
		jails.detainPlayer(1, inmate);

		JailbreakService service = new JailModuleConfig(mock(JavaPlugin.class), mock(DependencyContainer.class))
				.jailbreakService(jails, support.volumes, loader);

		assertNotNull(service);
		Player player = mock(Player.class);
		when(player.getUniqueId()).thenReturn(inmate);
		Block bricks = mock(Block.class);
		when(bricks.getType()).thenReturn(Material.CRACKED_STONE_BRICKS);
		when(bricks.getLocation()).thenReturn(support.at(5, 65, 0));
		assertTrue(service.isWall(player, bricks));
		verify(loader, atLeastOnce()).get();
	}

	@Test
	@DisplayName("installJail hands DetainmentService a smuggle predicate (lockpicks only) and a wall predicate (wall + lockpick)")
	@SuppressWarnings({"rawtypes", "unchecked"})
	void installJailWiresTheJailbreakSeams() {
		JailTestSupport support = new JailTestSupport();
		support.regions.create("jail-1-cells", support.at(0, 60, 0), support.at(10, 70, 10), "jail_cells");
		JailRegistry jails = new JailRegistry();
		jails.setJailLocation(1, support.at(5, 64, 5), 4);
		UUID inmate = UUID.randomUUID();
		jails.detainPlayer(1, inmate);

		DependencyContainer container  = mock(DependencyContainer.class);
		DetainmentService   detainment = mock(DetainmentService.class);
		JailConfigLoader    loader     = mock(JailConfigLoader.class);
		when(loader.get()).thenReturn(JailTestSupport.shipped());
		JailVolumes volumes = support.volumes;
		JailbreakService jailbreak = new JailModuleConfig(mock(JavaPlugin.class), container)
				.jailbreakService(jails, volumes, loader);
		when(container.getInstance(DetainmentService.class)).thenReturn(detainment);
		when(container.getInstance(PaperworkView.class)).thenReturn(mock(PaperworkView.class));
		when(container.getInstance(CommissaryView.class)).thenReturn(mock(CommissaryView.class));
		when(container.getInstance(JailConfigLoader.class)).thenReturn(loader);
		when(container.getInstance(JailRegistry.class)).thenReturn(jails);
		when(container.getInstance(JailVolumes.class)).thenReturn(volumes);
		when(container.getInstance(JailbreakService.class)).thenReturn(jailbreak);

		try (MockedStatic<UniqueItemUtil> util = mockStatic(UniqueItemUtil.class)) {
			new JailModuleConfig(mock(JavaPlugin.class), container).installJail();

			ArgumentCaptor<BiPredicate> smuggle = ArgumentCaptor.forClass(BiPredicate.class);
			ArgumentCaptor<BiPredicate> wallGate = ArgumentCaptor.forClass(BiPredicate.class);
			verify(detainment).setSmuggle(smuggle.capture());
			verify(detainment).setJailbreakWall(wallGate.capture());

			Player player = mock(Player.class);
			when(player.getUniqueId()).thenReturn(inmate);
			PlayerInventory inventory = mock(PlayerInventory.class);
			when(player.getInventory()).thenReturn(inventory);
			ItemStack pick = mock(ItemStack.class);
			ItemStack bread = mock(ItemStack.class);
			util.when(() -> UniqueItemUtil.getUniqueItemKey(pick)).thenReturn("lockpick");

			BiPredicate<Player, ItemStack> canSmuggle = smuggle.getValue();
			assertTrue(canSmuggle.test(player, pick));
			assertFalse(canSmuggle.test(player, bread));

			Block bricks = mock(Block.class);
			when(bricks.getType()).thenReturn(Material.CRACKED_STONE_BRICKS);
			when(bricks.getLocation()).thenReturn(support.at(5, 65, 0));
			BiPredicate<Player, Block> canWall = wallGate.getValue();
			when(inventory.getContents()).thenReturn(new ItemStack[] {pick});
			assertTrue(canWall.test(player, bricks), "the wall, with a lockpick on him");
			when(inventory.getContents()).thenReturn(new ItemStack[] {bread});
			assertFalse(canWall.test(player, bricks), "no lockpick on him");
		}
	}
}
