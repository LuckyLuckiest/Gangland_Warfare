package org.luckyraven.gangland.copsncrooks.config;

import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.luckyraven.gangland.copsncrooks.detainment.DetainmentService;
import org.luckyraven.gangland.copsncrooks.detainment.economy.DetainmentEconomyContract;
import org.luckyraven.gangland.copsncrooks.detainment.paperwork.PaperworkView;
import org.luckyraven.gangland.copsncrooks.detainment.sentence.SentenceService;
import org.luckyraven.gangland.copsncrooks.jail.JailConfigLoader;
import org.luckyraven.gangland.copsncrooks.jail.JailMessages;
import org.luckyraven.gangland.copsncrooks.jail.JailRegistry;
import org.luckyraven.gangland.copsncrooks.jail.JailSettings;
import org.luckyraven.gangland.copsncrooks.jail.JailTestSupport;
import org.luckyraven.gangland.copsncrooks.jail.commissary.CommissaryView;
import org.luckyraven.gangland.copsncrooks.jail.quarry.QuarryService;
import org.luckyraven.gangland.copsncrooks.jail.volume.JailVolumes;
import org.luckyraven.gangland.copsncrooks.listener.jail.QuarryListener;
import org.luckyraven.gangland.copsncrooks.listener.jail.YardCrimeListener;
import org.luckyraven.gangland.copsncrooks.place.AdminRegionRegistry;
import org.luckyraven.keystone.bean.autowire.DependencyContainer;
import org.luckyraven.keystone.bean.listener.ListenerHandler;
import org.luckyraven.keystone.inventory.InventoryService;
import org.luckyraven.keystone.persistence.FileManager;
import org.luckyraven.keystone.persistence.repository.IRepository;
import org.mockito.ArgumentCaptor;

import java.util.List;
import java.util.UUID;
import java.util.function.BiPredicate;
import java.util.Set;
import java.util.function.BooleanSupplier;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Lane jail wiring: every bean method really produces its bean (a bean method left as a stub would stop the server at
 * boot), the {@code @PostConstruct} installs the two seams, and the two new listeners are discoverable by the module's
 * listener scan. (The fnd test that pins the skeleton to {@code @Configuration(phase = CONFIG)} stays as it is; the
 * jailbreak lane appends beans to this class, so nothing here counts its methods.)
 */
@DisplayName("JailModuleConfig - beans, seams, listeners")
@SuppressWarnings("unchecked")
class JailModuleConfigTest {

	private final JailModuleConfig config = new JailModuleConfig(mock(JavaPlugin.class),
	                                                             mock(DependencyContainer.class));

	@Test
	@DisplayName("jailConfigLoader registers itself with the file manager and loads jail.yml")
	void loaderBean() {
		FileManager fileManager = mock(FileManager.class);

		JailConfigLoader loader = config.jailConfigLoader(fileManager);

		assertNotNull(loader);
		verify(fileManager).registerInitializer(loader);
		verify(fileManager).initializeAll();
	}

	@Test
	@DisplayName("jailMessages registers itself with the file manager")
	void messagesBean() {
		FileManager fileManager = mock(FileManager.class);

		JailMessages messages = config.jailMessages(fileManager);

		assertNotNull(messages);
		verify(fileManager).registerInitializer(messages);
	}

	@Test
	@DisplayName("jailVolumes is built over the admin region registry")
	void volumesBean() {
		assertNotNull(config.jailVolumes(new AdminRegionRegistry(mock(IRepository.class))));
	}

	@Test
	@DisplayName("quarryService reads the settings live from the loader")
	void quarryServiceBean() {
		JailConfigLoader loader = mock(JailConfigLoader.class);
		when(loader.get()).thenReturn(JailTestSupport.shipped());

		QuarryService quarry = config.quarryService(mock(SentenceService.class), loader);

		assertNotNull(quarry);
		// nobody is serving a sentence in this fixture, so the credit is NONE; what matters is that it asked the loader
		quarry.credit(java.util.UUID.randomUUID());
		verify(loader, org.mockito.Mockito.atLeastOnce()).get();
	}

	@Test
	@DisplayName("commissaryView follows Jail.Commissary.Enabled live")
	void commissaryBean() {
		JailConfigLoader loader = mock(JailConfigLoader.class);
		when(loader.get()).thenReturn(JailTestSupport.shipped());

		CommissaryView view = config.commissaryView(mock(InventoryService.class),
		                                            mock(DetainmentEconomyContract.class), loader,
		                                            mock(JailMessages.class));

		assertNotNull(view);
		assertTrue(view.enabled());
		JailSettings shipped = JailTestSupport.shipped();
		when(loader.get()).thenReturn(new JailSettings(true, false, shipped.quarry(),
		                                               new JailSettings.Commissary(false, List.of()), shipped.yard()));
		assertFalse(view.enabled());
	}

	@Test
	@DisplayName("QuarryListener and YardCrimeListener are @ListenerHandler classes under the scanned listener package")
	void listenersAreScanned() {
		for (Class<?> listener : Set.of(QuarryListener.class, YardCrimeListener.class)) {
			assertNotNull(listener.getAnnotation(ListenerHandler.class), listener.getSimpleName());
			assertTrue(listener.getPackageName().startsWith("org.luckyraven.gangland.copsncrooks.listener"),
			           listener.getPackageName());
		}
	}

	@Test
	@DisplayName("installJail hands the paperwork menu the commissary and DetainmentService a live Blind_In_Jail switch")
	void installJailWiresTheSeams() {
		DependencyContainer container  = mock(DependencyContainer.class);
		DetainmentService   detainment = mock(DetainmentService.class);
		PaperworkView       paperwork  = mock(PaperworkView.class);
		CommissaryView      commissary = mock(CommissaryView.class);
		JailConfigLoader    loader     = mock(JailConfigLoader.class);
		when(container.getInstance(DetainmentService.class)).thenReturn(detainment);
		when(container.getInstance(PaperworkView.class)).thenReturn(paperwork);
		when(container.getInstance(CommissaryView.class)).thenReturn(commissary);
		when(container.getInstance(JailConfigLoader.class)).thenReturn(loader);
		when(loader.get()).thenReturn(JailTestSupport.settings(false, 5, 0.5, 1000L));
		JailRegistry jailRegistry = new JailRegistry();
		JailVolumes  volumes      = new JailTestSupport().volumes;
		when(container.getInstance(JailRegistry.class)).thenReturn(jailRegistry);
		when(container.getInstance(JailVolumes.class)).thenReturn(volumes);

		new JailModuleConfig(mock(JavaPlugin.class), container).installJail();

		verify(paperwork).setCommissary(commissary);
		ArgumentCaptor<BooleanSupplier> blind = ArgumentCaptor.forClass(BooleanSupplier.class);
		verify(detainment).setBlindInJail(blind.capture());
		assertFalse(blind.getValue().getAsBoolean(), "Blind_In_Jail false by default");

		when(loader.get()).thenReturn(JailTestSupport.settings(true, 5, 0.5, 1000L));
		assertTrue(blind.getValue().getAsBoolean(), "the switch is read live from the loader");
	}

	@Test
	@DisplayName("installJail hands DetainmentService a quarryDig predicate: own jail's quarry volume and a quarry material only")
	@SuppressWarnings("rawtypes")
	void installJailWiresTheQuarryDigPredicate() {
		JailTestSupport support = new JailTestSupport();
		support.regions.create("jail-1-quarry", support.at(0, 60, 0), support.at(10, 70, 10), "jail_quarry");
		JailRegistry jails = new JailRegistry();
		jails.setJailLocation(1, support.at(50, 64, 50), 4);
		jails.setJailLocation(2, support.at(80, 64, 80), 4);
		UUID inmate = UUID.randomUUID();
		jails.detainPlayer(1, inmate);
		UUID other = UUID.randomUUID();
		jails.detainPlayer(2, other);

		DependencyContainer container  = mock(DependencyContainer.class);
		DetainmentService   detainment = mock(DetainmentService.class);
		JailConfigLoader    loader     = mock(JailConfigLoader.class);
		when(container.getInstance(DetainmentService.class)).thenReturn(detainment);
		when(container.getInstance(PaperworkView.class)).thenReturn(mock(PaperworkView.class));
		when(container.getInstance(CommissaryView.class)).thenReturn(mock(CommissaryView.class));
		when(container.getInstance(JailConfigLoader.class)).thenReturn(loader);
		when(container.getInstance(JailRegistry.class)).thenReturn(jails);
		when(container.getInstance(JailVolumes.class)).thenReturn(support.volumes);
		when(loader.get()).thenReturn(JailTestSupport.shipped());

		new JailModuleConfig(mock(JavaPlugin.class), container).installJail();

		ArgumentCaptor<BiPredicate> captor = ArgumentCaptor.forClass(BiPredicate.class);
		verify(detainment).setQuarryDig(captor.capture());
		BiPredicate<Player, Block> dig = captor.getValue();

		Player inmatePlayer = mock(Player.class);
		when(inmatePlayer.getUniqueId()).thenReturn(inmate);
		Player otherPlayer = mock(Player.class);
		when(otherPlayer.getUniqueId()).thenReturn(other);
		Block stoneInside = block(Material.STONE, support.at(5, 65, 5));
		assertTrue(dig.test(inmatePlayer, stoneInside), "own quarry, quarry material");
		assertFalse(dig.test(otherPlayer, stoneInside), "another jail's inmate");
		assertFalse(dig.test(inmatePlayer, block(Material.DIRT, support.at(5, 65, 5))), "not a quarry material");
		assertFalse(dig.test(inmatePlayer, block(Material.STONE, support.at(30, 65, 30))), "outside the quarry volume");

		when(loader.get()).thenReturn(new JailSettings(true, false,
		                                               new JailSettings.Quarry(false, 5, 0.5, 1000L, List.of("STONE")),
		                                               JailTestSupport.shipped().commissary(),
		                                               JailTestSupport.shipped().yard()));
		assertFalse(dig.test(inmatePlayer, stoneInside), "Quarry.Enabled false, read live");
	}

	private static Block block(Material type, org.bukkit.Location at) {
		Block block = mock(Block.class);
		when(block.getType()).thenReturn(type);
		when(block.getLocation()).thenReturn(at);
		return block;
	}
}
