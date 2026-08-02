package com.lifesteal.auction;

import com.lifesteal.auction.commands.AuctionCommand;
import com.lifesteal.auction.gui.AuctionGuiListener;
import com.lifesteal.auction.storage.AuctionStorage;
import org.bukkit.plugin.java.JavaPlugin;

public class AuctionPlugin extends JavaPlugin {

    private EconomyManager economyManager;
    private AuctionStorage storage;
    private AuctionGuiListener guiListener;

    @Override
    public void onEnable() {
        if (!getDataFolder().exists()) {
            getDataFolder().mkdirs();
        }

        economyManager = new EconomyManager();
        if (!economyManager.setup(this)) {
            getLogger().severe("Vault (or an economy plugin) not found! Disabling SimpleAuctionHouse.");
            getServer().getPluginManager().disablePlugin(this);
            return;
        }

        storage = new AuctionStorage(this);

        AuctionCommand commandExecutor = new AuctionCommand(this);
        getCommand("auction").setExecutor(commandExecutor);
        getCommand("auction").setTabCompleter(commandExecutor);

        guiListener = new AuctionGuiListener(this);
        getServer().getPluginManager().registerEvents(guiListener, this);

        getLogger().info("SimpleAuctionHouse enabled.");
    }

    @Override
    public void onDisable() {
        if (storage != null) {
            storage.save();
        }
    }

    public EconomyManager getEconomyManager() {
        return economyManager;
    }

    public AuctionStorage getStorage() {
        return storage;
    }

    public AuctionGuiListener getGuiListener() {
        return guiListener;
    }
}
