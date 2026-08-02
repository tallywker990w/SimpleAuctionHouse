package com.lifesteal.auction.storage;

import com.lifesteal.auction.models.Listing;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.util.*;
import java.util.logging.Level;

/**
 * Handles persistence of active listings and pending "collect box" payouts
 * (money owed to sellers, or items owed to buyers if their inventory was full).
 */
public class AuctionStorage {

    private final JavaPlugin plugin;
    private final File listingsFile;
    private final File payoutsFile;

    private final Map<UUID, Listing> listings = new LinkedHashMap<>();
    // player UUID -> list of items waiting to be collected (unsold expired items, or purchased items that didn't fit)
    private final Map<UUID, List<ItemStack>> pendingItems = new HashMap<>();
    // player UUID -> money waiting to be collected (from sales)
    private final Map<UUID, Double> pendingMoney = new HashMap<>();

    public AuctionStorage(JavaPlugin plugin) {
        this.plugin = plugin;
        this.listingsFile = new File(plugin.getDataFolder(), "listings.yml");
        this.payoutsFile = new File(plugin.getDataFolder(), "payouts.yml");
        load();
    }

    public Collection<Listing> getAllListings() {
        return listings.values();
    }

    public Listing getListing(UUID id) {
        return listings.get(id);
    }

    public void addListing(Listing listing) {
        listings.put(listing.getId(), listing);
        save();
    }

    public void removeListing(UUID id) {
        listings.remove(id);
        save();
    }

    public void addPendingMoney(UUID player, double amount) {
        pendingMoney.merge(player, amount, Double::sum);
        save();
    }

    public void addPendingItem(UUID player, ItemStack item) {
        pendingItems.computeIfAbsent(player, k -> new ArrayList<>()).add(item);
        save();
    }

    public double getPendingMoney(UUID player) {
        return pendingMoney.getOrDefault(player, 0.0);
    }

    public List<ItemStack> getPendingItems(UUID player) {
        return pendingItems.getOrDefault(player, new ArrayList<>());
    }

    public void clearPendingMoney(UUID player) {
        pendingMoney.remove(player);
        save();
    }

    public void clearPendingItems(UUID player) {
        pendingItems.remove(player);
        save();
    }

    public void removePendingItem(UUID player, ItemStack item) {
        List<ItemStack> items = pendingItems.get(player);
        if (items != null) {
            items.remove(item);
            if (items.isEmpty()) pendingItems.remove(player);
            save();
        }
    }

    public boolean hasPending(UUID player) {
        return pendingMoney.containsKey(player) || pendingItems.containsKey(player);
    }

    private void load() {
        if (listingsFile.exists()) {
            YamlConfiguration yml = YamlConfiguration.loadConfiguration(listingsFile);
            for (String key : yml.getKeys(false)) {
                try {
                    UUID id = UUID.fromString(key);
                    UUID sellerId = UUID.fromString(yml.getString(key + ".sellerId"));
                    String sellerName = yml.getString(key + ".sellerName");
                    ItemStack item = yml.getItemStack(key + ".item");
                    double price = yml.getDouble(key + ".price");
                    long listedAt = yml.getLong(key + ".listedAt");
                    listings.put(id, new Listing(id, sellerId, sellerName, item, price, listedAt));
                } catch (Exception e) {
                    plugin.getLogger().log(Level.WARNING, "Failed to load listing " + key, e);
                }
            }
        }

        if (payoutsFile.exists()) {
            YamlConfiguration yml = YamlConfiguration.loadConfiguration(payoutsFile);
            if (yml.isConfigurationSection("money")) {
                for (String key : yml.getConfigurationSection("money").getKeys(false)) {
                    pendingMoney.put(UUID.fromString(key), yml.getDouble("money." + key));
                }
            }
            if (yml.isConfigurationSection("items")) {
                for (String key : yml.getConfigurationSection("items").getKeys(false)) {
                    List<ItemStack> items = new ArrayList<>();
                    List<?> raw = yml.getList("items." + key);
                    if (raw != null) {
                        for (Object o : raw) {
                            if (o instanceof ItemStack) items.add((ItemStack) o);
                        }
                    }
                    pendingItems.put(UUID.fromString(key), items);
                }
            }
        }
    }

    public void save() {
        try {
            YamlConfiguration yml = new YamlConfiguration();
            for (Listing l : listings.values()) {
                String key = l.getId().toString();
                yml.set(key + ".sellerId", l.getSellerId().toString());
                yml.set(key + ".sellerName", l.getSellerName());
                yml.set(key + ".item", l.getItem());
                yml.set(key + ".price", l.getPrice());
                yml.set(key + ".listedAt", l.getListedAt());
            }
            yml.save(listingsFile);

            YamlConfiguration payoutYml = new YamlConfiguration();
            for (Map.Entry<UUID, Double> entry : pendingMoney.entrySet()) {
                payoutYml.set("money." + entry.getKey(), entry.getValue());
            }
            for (Map.Entry<UUID, List<ItemStack>> entry : pendingItems.entrySet()) {
                payoutYml.set("items." + entry.getKey(), entry.getValue());
            }
            payoutYml.save(payoutsFile);
        } catch (IOException e) {
            plugin.getLogger().log(Level.SEVERE, "Failed to save auction data", e);
        }
    }
}
