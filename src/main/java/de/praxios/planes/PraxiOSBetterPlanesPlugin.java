package de.praxios.planes;

import de.praxios.planes.command.BetterPlanesCommand;
import de.praxios.planes.core.bridge.PraxiOSServiceBridge;
import de.praxios.planes.core.config.ConfigManager;
import de.praxios.planes.core.config.MessageManager;
import de.praxios.planes.core.safety.PlacementValidator;
import de.praxios.planes.core.scheduler.FoliaScheduler;
import de.praxios.planes.core.trust.TransferHandshakeManager;
import de.praxios.planes.core.ui.GuiManager;
import de.praxios.planes.crafting.PlaneItemFactory;
import de.praxios.planes.crafting.PlaneRecipeRegistry;
import de.praxios.planes.gui.FleetOverviewGui;
import de.praxios.planes.hook.HookManager;
import de.praxios.planes.listener.BeaconListener;
import de.praxios.planes.listener.ChunkLifecycleListener;
import de.praxios.planes.listener.CraftingAndStorageGuardListener;
import de.praxios.planes.listener.PilotInputListener;
import de.praxios.planes.listener.PlaneInteractionListener;
import de.praxios.planes.model.PlaneInstance;
import de.praxios.planes.physics.BeaconManager;
import de.praxios.planes.physics.BeaconNavigationManager;
import de.praxios.planes.physics.HangarDockManager;
import de.praxios.planes.physics.PlaneAudioEngine;
import de.praxios.planes.physics.PlaneManager;
import de.praxios.planes.storage.PlanePdcKeys;
import de.praxios.planes.storage.PlanePdcSerializer;
import de.praxios.planes.storage.SqlitePlaneRepository;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.util.Objects;

public final class PraxiOSBetterPlanesPlugin extends JavaPlugin {
    private static PraxiOSBetterPlanesPlugin instance;
    private FoliaScheduler scheduler;
    private ConfigManager config;
    private MessageManager messages;
    private PlanePdcKeys pdcKeys;
    private PlanePdcSerializer pdcSerializer;
    private PlaneItemFactory items;
    private PlaneRecipeRegistry recipes;
    private SqlitePlaneRepository repository;
    private PlacementValidator placementValidator;
    private GuiManager guiManager;
    private PlaneAudioEngine audio;
    private PlaneManager planeManager;
    private BeaconManager beacons;
    private BeaconNavigationManager navigation;
    private HangarDockManager dock;
    private HookManager hooks;
    private TransferHandshakeManager transfers;
    private PraxiOSServiceBridge serviceBridge;

    @Override
    public void onEnable() {
        instance = this;
        saveDefaultConfig();
        scheduler = new FoliaScheduler(this);
        config = new ConfigManager(this);
        messages = new MessageManager(this, config);
        pdcKeys = new PlanePdcKeys(this);
        pdcSerializer = new PlanePdcSerializer(pdcKeys, config);
        items = new PlaneItemFactory(pdcKeys, config);
        recipes = new PlaneRecipeRegistry(this, items, config);
        repository = new SqlitePlaneRepository(scheduler, new File(getDataFolder(), "planes.db"), getLogger());
        placementValidator = new PlacementValidator(this);
        guiManager = new GuiManager(this);
        planeManager = new PlaneManager(this);
        audio = new PlaneAudioEngine(this);
        beacons = new BeaconManager(this);
        navigation = new BeaconNavigationManager(this);
        dock = new HangarDockManager(this);
        hooks = new HookManager(this);
        transfers = new TransferHandshakeManager(this);
        serviceBridge = new PraxiOSServiceBridge(this);

        getServer().getPluginManager().registerEvents(guiManager, this);
        getServer().getPluginManager().registerEvents(audio, this);
        getServer().getPluginManager().registerEvents(new BeaconListener(this), this);
        getServer().getPluginManager().registerEvents(dock, this);
        getServer().getPluginManager().registerEvents(new ChunkLifecycleListener(this), this);
        getServer().getPluginManager().registerEvents(new PilotInputListener(this), this);
        getServer().getPluginManager().registerEvents(new PlaneInteractionListener(this), this);
        getServer().getPluginManager().registerEvents(new CraftingAndStorageGuardListener(this), this);
        BetterPlanesCommand command = new BetterPlanesCommand(this);
        Objects.requireNonNull(getCommand("betterplanes")).setExecutor(command);
        Objects.requireNonNull(getCommand("betterplanes")).setTabCompleter(command);
        getServer().getPluginManager().registerEvents(command, this);
        recipes.registerAll();
        serviceBridge.register(player -> guiManager.open(player, new de.praxios.planes.gui.AviationHubGui(this)));

        try {
            Class.forName("org.sqlite.JDBC");
        } catch (ClassNotFoundException exception) {
            getLogger().severe("SQLite JDBC driver is missing; placements remain locked: " + exception.getMessage());
        }
        repository.initialize().thenAccept(success -> scheduler.runGlobal(() -> {
            beacons.initialize();
            getLogger().info("SQLite JDBC verified with SELECT 1; database ready");
        }))
                .exceptionally(error -> {
                    getLogger().severe("SQLite initialization failed; Better Planes remains safely locked: " + error.getMessage());
                    return null;
                });
    }

    @Override
    public void onDisable() {
        if (repository != null) repository.beginShutdown();
        if (transfers != null) transfers.shutdown();
        if (guiManager != null) guiManager.closeAll();
        if (planeManager != null) planeManager.shutdown();
        if (audio != null) audio.shutdown();
        if (navigation != null) navigation.shutdown();
        if (beacons != null) beacons.shutdown();
        if (dock != null) dock.shutdown();
        if (serviceBridge != null) serviceBridge.unregister();
        if (recipes != null) recipes.unregisterAll();
        if (repository != null) repository.close(5000);
        if (scheduler != null) scheduler.shutdown();
        instance = null;
    }

    public void reloadBetterPlanes() {
        config.reload();
        messages.reload();
        recipes.registerAll();
        dock.shutdown();
    }

    public Component displayName(PlaneInstance plane) {
        return MiniMessage.miniMessage().deserialize(plane.customName());
    }

    public static PraxiOSBetterPlanesPlugin getInstance() { return instance; }
    public FoliaScheduler scheduler() { return scheduler; }
    public ConfigManager config() { return config; }
    public MessageManager messages() { return messages; }
    public PlanePdcKeys pdcKeys() { return pdcKeys; }
    public PlanePdcSerializer pdcSerializer() { return pdcSerializer; }
    public PlaneItemFactory items() { return items; }
    public PlaneRecipeRegistry recipes() { return recipes; }
    public SqlitePlaneRepository repository() { return repository; }
    public PlacementValidator placementValidator() { return placementValidator; }
    public GuiManager guiManager() { return guiManager; }
    public PlaneAudioEngine audio() { return audio; }
    public PlaneManager planeManager() { return planeManager; }
    public BeaconManager beacons() { return beacons; }
    public BeaconNavigationManager navigation() { return navigation; }
    public HangarDockManager dock() { return dock; }
    public HookManager hooks() { return hooks; }
    public TransferHandshakeManager transfers() { return transfers; }
    public PraxiOSServiceBridge serviceBridge() { return serviceBridge; }
}
