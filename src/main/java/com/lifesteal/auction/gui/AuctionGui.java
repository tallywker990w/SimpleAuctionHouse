package com.lifesteal.auction.gui;

import com.lifesteal.auction.AuctionPlugin;
import com.lifesteal.auction.models.Listing;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.*;
import java.util.stream.Collectors;

/**
 * Builds and manages the paginated "browse listings" GUI.
 * 45 slots for items (5 rows), bottom row reserved for navigation/search/sort controls.
 */
public class AuctionGui {

    public static final int ROWS = 6;
    public static final int ITEMS_PER_PAGE = 45; // rows 1-5
    public static final int NAV_ROW_START = 45;   // row 6 (0-indexed slots 45-53)

    public static final int SLOT_PREV = 45;
    public static final int SLOT_SEARCH = 48;
    public static final int SLOT_MY_LISTINGS = 49;
    public static final int SLOT_COLLECT = 50;
    public static final int SLOT_NEXT = 53;

    private final AuctionPlugin plugin;

    public AuctionGui(AuctionPlugin plugin) {
        this.plugin = plugin;
    }

    /**
     * Opens the browse GUI for a player.
     *
     * @param page        zero-indexed page number
     * @param searchQuery lowercase search string, or null/empty for none
     * @param mineOnly    if true, only show this player's own listings
     */
    public void open(Player player, int page, String searchQuery, boolean mineOnly) {
        List<Listing> all = new ArrayList<>(plugin.getStorage().getAllListings());

        // Sort newest first
        all.sort((a, b) -> Long.compare(b.getListedAt(), a.getListedAt()));

        if (mineOnly) {
            all = all.stream()
                    .filter(l -> l.getSellerId().equals(player.getUniqueId()))
                    .collect(Collectors.toList());
        }

        if (searchQuery != null && !searchQuery.isBlank()) {
            String q = searchQuery.toLowerCase();
            all = all.stream()
                    .filter(l -> matchesSearch(l, q))
                    .collect(Collectors.toList());
        }

        int totalPages = Math.max(1, (int) Math.ceil(all.size() / (double) ITEMS_PER_PAGE));
        page = Math.max(0, Math.min(page, totalPages - 1));

        String title = mineOnly ? "Auction House - My Listings" : "Auction House";
        if (searchQuery != null && !searchQuery.isBlank()) {
            title += " - \"" + searchQuery + "\"";
        }
        // Trim title to avoid overly long inventory names
        if (title.length() > 32) title = title.substring(0, 32);

        Inventory inv = Bukkit.createInventory(new AuctionGuiHolder(page, searchQuery, mineOnly), ROWS * 9, title);

        int startIndex = page * ITEMS_PER_PAGE;
        int endIndex = Math.min(startIndex + ITEMS_PER_PAGE, all.size());

        for (int i = startIndex; i < endIndex; i++) {
            Listing listing = all.get(i);
            inv.setItem(i - startIndex, buildListingIcon(listing));
        }

        // Navigation row
        if (page > 0) {
            inv.setItem(SLOT_PREV, namedItem(Material.ARROW, "§ePrevious Page"));
        }
        if (page < totalPages - 1) {
            inv.setItem(SLOT_NEXT, namedItem(Material.ARROW, "§eNext Page"));
        }

        inv.setItem(SLOT_SEARCH, namedItem(Material.OAK_SIGN, "§bSearch",
                "§7Click to search by item name",
                searchQuery != null && !searchQuery.isBlank() ? "§7Current: §f" + searchQuery : "§7No active search"));

        inv.setItem(SLOT_MY_LISTINGS, namedItem(Material.PLAYER_HEAD,
                mineOnly ? "§aShowing: My Listings" : "§7Show My Listings Only",
                "§7Click to toggle"));

        boolean hasPending = plugin.getStorage().hasPending(player.getUniqueId());
        inv.setItem(SLOT_COLLECT, namedItem(hasPending ? Material.CHEST : Material.ENDER_CHEST,
                hasPending ? "§a§lCollect Box §7(items waiting!)" : "§7Collect Box §8(empty)",
                "§7Click to collect sold item payouts",
                "§7and items that didn't fit your inventory"));

        // filler glass on empty nav slots for a clean look
        ItemStack filler = namedItem(Material.GRAY_STAINED_GLASS_PANE, " ");
        for (int slot = NAV_ROW_START; slot < NAV_ROW_START + 9; slot++) {
            if (inv.getItem(slot) == null) {
                inv.setItem(slot, filler);
            }
        }

        player.openInventory(inv);
    }

    private boolean matchesSearch(Listing listing, String lowerQuery) {
        ItemStack item = listing.getItem();
        if (item.hasItemMeta() && item.getItemMeta().hasDisplayName()) {
            if (item.getItemMeta().getDisplayName().toLowerCase().contains(lowerQuery)) {
                return true;
            }
        }
        String typeName = item.getType().name().toLowerCase().replace('_', ' ');
        return typeName.contains(lowerQuery);
    }

    /**
     * Builds the icon shown in the browse grid: a clone of the item with
     * price/seller info appended to its lore.
     */
    public ItemStack buildListingIcon(Listing listing) {
        ItemStack display = listing.getItem().clone();
        ItemMeta meta = display.getItemMeta();
        List<String> lore = new ArrayList<>();
        if (meta.hasLore()) {
            lore.addAll(meta.getLore());
            lore.add("");
        }
        lore.add("§7Seller: §f" + listing.getSellerName());
        lore.add("§7Price: §a" + plugin.getEconomyManager().format(listing.getPrice()));
        lore.add("");
        lore.add("§eClick to purchase");
        meta.setLore(lore);
        display.setItemMeta(meta);
        return display;
    }

    private ItemStack namedItem(Material material, String name, String... lore) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(name);
        if (lore.length > 0) {
            meta.setLore(Arrays.asList(lore));
        }
        item.setItemMeta(meta);
        return item;
    }
}
