package com.lifesteal.auction.gui;

import com.lifesteal.auction.AuctionPlugin;
import com.lifesteal.auction.models.Listing;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Handles clicks in the auction browse GUI: pagination, search prompt,
 * "my listings" toggle, purchasing, collecting payouts, and canceling own listings.
 */
public class AuctionGuiListener implements Listener {

    private final AuctionPlugin plugin;
    private final AuctionGui gui;

    // players currently typing a chat-based search query
    private final Set<UUID> awaitingSearchInput = ConcurrentHashMap.newKeySet();

    public AuctionGuiListener(AuctionPlugin plugin) {
        this.plugin = plugin;
        this.gui = new AuctionGui(plugin);
    }

    public AuctionGui getGui() {
        return gui;
    }

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        InventoryHolder rawHolder = event.getInventory().getHolder();
        if (!(rawHolder instanceof AuctionGuiHolder holder)) {
            return;
        }

        event.setCancelled(true);

        if (!(event.getWhoClicked() instanceof Player player)) {
            return;
        }

        int slot = event.getRawSlot();
        // Only handle clicks within the top (auction) inventory
        if (slot < 0 || slot >= AuctionGui.ROWS * 9) {
            return;
        }

        if (slot == AuctionGui.SLOT_PREV) {
            gui.open(player, holder.getPage() - 1, holder.getSearchQuery(), holder.isMineOnly());
            return;
        }
        if (slot == AuctionGui.SLOT_NEXT) {
            gui.open(player, holder.getPage() + 1, holder.getSearchQuery(), holder.isMineOnly());
            return;
        }
        if (slot == AuctionGui.SLOT_SEARCH) {
            player.closeInventory();
            player.sendMessage("§b[Auction] §fType your search in chat, or type §7\"cancel\" §fto cancel, §7\"clear\" §fto reset search.");
            awaitingSearchInput.add(player.getUniqueId());
            return;
        }
        if (slot == AuctionGui.SLOT_MY_LISTINGS) {
            gui.open(player, 0, holder.getSearchQuery(), !holder.isMineOnly());
            return;
        }
        if (slot == AuctionGui.SLOT_COLLECT) {
            collectPayouts(player);
            gui.open(player, holder.getPage(), holder.getSearchQuery(), holder.isMineOnly());
            return;
        }
        if (slot >= AuctionGui.NAV_ROW_START) {
            // filler glass or empty nav slot
            return;
        }

        // Otherwise: clicked on a listing icon
        ItemStack clicked = event.getCurrentItem();
        if (clicked == null || clicked.getType() == Material.AIR) {
            return;
        }

        handleListingClick(player, holder, slot, event.getClick());
    }

    private void handleListingClick(Player player, AuctionGuiHolder holder, int visualSlot, ClickType clickType) {
        List<Listing> all = new ArrayList<>(plugin.getStorage().getAllListings());
        all.sort((a, b) -> Long.compare(b.getListedAt(), a.getListedAt()));

        if (holder.isMineOnly()) {
            all.removeIf(l -> !l.getSellerId().equals(player.getUniqueId()));
        }
        if (holder.getSearchQuery() != null && !holder.getSearchQuery().isBlank()) {
            String q = holder.getSearchQuery().toLowerCase();
            all.removeIf(l -> {
                ItemStack item = l.getItem();
                boolean nameMatch = item.hasItemMeta() && item.getItemMeta().hasDisplayName()
                        && item.getItemMeta().getDisplayName().toLowerCase().contains(q);
                boolean typeMatch = item.getType().name().toLowerCase().replace('_', ' ').contains(q);
                return !(nameMatch || typeMatch);
            });
        }

        int index = holder.getPage() * AuctionGui.ITEMS_PER_PAGE + visualSlot;
        if (index < 0 || index >= all.size()) {
            return;
        }
        Listing listing = all.get(index);

        if (listing.getSellerId().equals(player.getUniqueId())) {
            // Own listing -> cancel/reclaim it instead of buying
            plugin.getStorage().removeListing(listing.getId());
            plugin.getStorage().addPendingItem(player.getUniqueId(), listing.getItem());
            player.sendMessage("§e[Auction] §fYou removed your listing. Collect it from the Collect Box.");
            gui.open(player, holder.getPage(), holder.getSearchQuery(), holder.isMineOnly());
            return;
        }

        purchaseListing(player, listing, holder);
    }

    private void purchaseListing(Player player, Listing listing, AuctionGuiHolder holder) {
        double price = listing.getPrice();

        if (!plugin.getEconomyManager().has(player, price)) {
            player.sendMessage("§c[Auction] §fYou don't have enough money. Price: "
                    + plugin.getEconomyManager().format(price));
            return;
        }

        // Re-check the listing still exists (avoid race if two players buy simultaneously)
        Listing current = plugin.getStorage().getListing(listing.getId());
        if (current == null) {
            player.sendMessage("§c[Auction] §fThat listing is no longer available.");
            gui.open(player, holder.getPage(), holder.getSearchQuery(), holder.isMineOnly());
            return;
        }

        plugin.getEconomyManager().withdraw(player, price);
        plugin.getStorage().removeListing(current.getId());

        // give item directly if space, else queue it in collect box
        ItemStack itemCopy = current.getItem().clone();
        Map<Integer, ItemStack> leftover = player.getInventory().addItem(itemCopy);
        if (!leftover.isEmpty()) {
            for (ItemStack remaining : leftover.values()) {
                plugin.getStorage().addPendingItem(player.getUniqueId(), remaining);
            }
            player.sendMessage("§e[Auction] §fYour inventory was full, item sent to your Collect Box.");
        }

        // pay the seller (offline-safe via pending money)
        plugin.getStorage().addPendingMoney(current.getSellerId(), price);

        player.sendMessage("§a[Auction] §fPurchased for " + plugin.getEconomyManager().format(price) + "!");

        Player seller = Bukkit.getPlayer(current.getSellerId());
        if (seller != null && seller.isOnline()) {
            seller.sendMessage("§a[Auction] §fYour listing sold for "
                    + plugin.getEconomyManager().format(price) + "! Collect it with /ah.");
        }

        gui.open(player, holder.getPage(), holder.getSearchQuery(), holder.isMineOnly());
    }

    /**
     * Pays out any pending money and gives any pending items (that didn't
     * fit at time of purchase, or were reclaimed from a cancelled listing).
     */
    public void collectPayouts(Player player) {
        double money = plugin.getStorage().getPendingMoney(player.getUniqueId());
        if (money > 0) {
            plugin.getEconomyManager().deposit(player, money);
            plugin.getStorage().clearPendingMoney(player.getUniqueId());
            player.sendMessage("§a[Auction] §fCollected " + plugin.getEconomyManager().format(money) + "!");
        }

        List<ItemStack> items = new ArrayList<>(plugin.getStorage().getPendingItems(player.getUniqueId()));
        if (!items.isEmpty()) {
            Iterator<ItemStack> it = items.iterator();
            while (it.hasNext()) {
                ItemStack item = it.next();
                Map<Integer, ItemStack> leftover = player.getInventory().addItem(item);
                if (leftover.isEmpty()) {
                    plugin.getStorage().removePendingItem(player.getUniqueId(), item);
                } else {
                    // inventory full again, stop trying
                    break;
                }
            }
            player.sendMessage("§a[Auction] §fCollected items from your box.");
        }

        if (money <= 0 && items.isEmpty()) {
            player.sendMessage("§7[Auction] §fYour collect box is empty.");
        }
    }

    @EventHandler
    public void onChatSearch(AsyncChatEvent event) {
        Player player = event.getPlayer();
        if (!awaitingSearchInput.contains(player.getUniqueId())) {
            return;
        }
        event.setCancelled(true);
        awaitingSearchInput.remove(player.getUniqueId());

        String message = PlainTextComponentSerializer.plainText()
                .serialize(event.message()).trim();
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (message.equalsIgnoreCase("cancel")) {
                player.sendMessage("§7[Auction] §fSearch cancelled.");
                gui.open(player, 0, null, false);
            } else if (message.equalsIgnoreCase("clear")) {
                gui.open(player, 0, null, false);
            } else {
                gui.open(player, 0, message, false);
            }
        });
    }
}
