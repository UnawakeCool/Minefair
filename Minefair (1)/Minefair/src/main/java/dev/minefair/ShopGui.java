package dev.minefair;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** The Craftcoin Shop: hats in the top half, emotes in the bottom half. */
public final class ShopGui implements Listener {

    private static final int HAT_FIRST = 9, HAT_LAST = 26;
    private static final int EMOTE_FIRST = 36, EMOTE_LAST = 53;

    private static final class Holder implements InventoryHolder {
        final Map<Integer, Object> entries = new HashMap<>();
        Inventory inventory;

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }

    private final Minefair plugin;

    public ShopGui(Minefair plugin) {
        this.plugin = plugin;
    }

    public void open(Player p) {
        Holder holder = new Holder();
        holder.inventory = Bukkit.createInventory(holder, 54, plugin.parse("<gold><bold>Craftcoin Shop"));
        render(p, holder);
        p.openInventory(holder.inventory);
    }

    // ---- drawing -----------------------------------------------------------

    private void render(Player p, Holder holder) {
        Inventory inv = holder.inventory;
        CosmeticManager cm = plugin.cosmetics();
        EconomyManager eco = plugin.economy();
        UUID id = p.getUniqueId();

        inv.clear();
        holder.entries.clear();

        ItemStack pane = plain(Material.GRAY_STAINED_GLASS_PANE, " ", List.of());
        for (int i = 0; i < 9; i++) inv.setItem(i, pane);
        for (int i = 27; i < 36; i++) inv.setItem(i, pane);

        inv.setItem(2, plain(Material.LEATHER_HELMET, "<gold><bold>Hats", List.of("<gray>Click a hat to buy or wear it.")));
        inv.setItem(4, plain(Material.GOLD_INGOT, "<gold><bold>Your balance",
                List.of("<yellow>" + eco.format(eco.balance(id)))));
        inv.setItem(31, plain(Material.NOTE_BLOCK, "<gold><bold>Emotes", List.of("<gray>Click an emote to buy or play it.")));

        int slot = HAT_FIRST;
        for (CosmeticManager.Hat hat : cm.hats()) {
            if (slot > HAT_LAST) break;
            inv.setItem(slot, hatIcon(id, hat));
            holder.entries.put(slot++, hat);
        }

        slot = EMOTE_FIRST;
        for (CosmeticManager.Emote emote : cm.emotes()) {
            if (slot > EMOTE_LAST) break;
            inv.setItem(slot, emoteIcon(id, emote));
            holder.entries.put(slot++, emote);
        }
    }

    private ItemStack hatIcon(UUID id, CosmeticManager.Hat hat) {
        CosmeticManager cm = plugin.cosmetics();
        ItemStack item = cm.hatItem(hat, false);
        ItemMeta meta = item.getItemMeta();
        boolean worn = hat.id().equals(cm.equipped(id));
        if (worn) {
            meta.setEnchantmentGlintOverride(true);
            meta.lore(lines("<green>Equipped", "<gray>Click to take off"));
        } else if (cm.owns(id, hat)) {
            meta.lore(lines("<green>Owned", "<gray>Click to wear"));
        } else {
            meta.lore(lines("<gray>Price: <gold>" + plugin.economy().format(hat.price()), "<yellow>Click to buy"));
        }
        meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES);
        item.setItemMeta(meta);
        return item;
    }

    private ItemStack emoteIcon(UUID id, CosmeticManager.Emote emote) {
        List<String> lore = plugin.cosmetics().owns(id, emote)
                ? List.of("<green>Owned", "<gray>Click to play")
                : List.of("<gray>Price: <gold>" + plugin.economy().format(emote.price()), "<yellow>Click to buy");
        ItemStack item = new ItemStack(emote.icon());
        ItemMeta meta = item.getItemMeta();
        meta.displayName(plugin.parse("<!italic><gold><n>", Placeholder.unparsed("n", emote.name())));
        meta.lore(lines(lore.toArray(new String[0])));
        meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES);
        item.setItemMeta(meta);
        return item;
    }

    private ItemStack plain(Material material, String nameMini, List<String> loreMini) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(nameMini.isBlank() || nameMini.equals(" ") ? Component.text(" ") : plugin.parse("<!italic>" + nameMini));
        meta.lore(lines(loreMini.toArray(new String[0])));
        meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES);
        item.setItemMeta(meta);
        return item;
    }

    private List<Component> lines(String... mini) {
        return java.util.Arrays.stream(mini).map(l -> plugin.parse("<!italic>" + l)).toList();
    }

    // ---- clicks ------------------------------------------------------------

    private static Holder holderOf(Inventory inv) {
        return inv.getHolder(false) instanceof Holder h ? h : null;
    }

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        Holder holder = holderOf(e.getView().getTopInventory());
        if (holder == null) return;
        e.setCancelled(true);

        if (!(e.getWhoClicked() instanceof Player p)) return;
        if (e.getClickedInventory() != e.getView().getTopInventory()) return;

        Object entry = holder.entries.get(e.getSlot());
        if (entry == null) return;

        CosmeticManager cm = plugin.cosmetics();
        UUID id = p.getUniqueId();

        if (entry instanceof CosmeticManager.Hat hat) {
            if (!cm.owns(id, hat)) {
                cm.buy(p, hat);
            } else if (hat.id().equals(cm.equipped(id))) {
                cm.unequip(p);
            } else {
                cm.equipHat(p, hat);
            }
            render(p, holder);
        } else if (entry instanceof CosmeticManager.Emote emote) {
            if (!cm.owns(id, emote)) {
                cm.buy(p, emote);
                render(p, holder);
            } else {
                p.closeInventory();
                cm.playEmote(p, emote);
            }
        }
    }

    @EventHandler
    public void onDrag(InventoryDragEvent e) {
        if (holderOf(e.getView().getTopInventory()) != null) e.setCancelled(true);
    }
}
