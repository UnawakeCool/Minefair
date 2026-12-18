package dev.minefair;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;

/** Keeps worn hats cosmetic: they can't be taken off by accident, dropped, or kept on after a relog. */
public final class CosmeticListener implements Listener {

    private final Minefair plugin;

    public CosmeticListener(Minefair plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        Bukkit.getScheduler().runTask(plugin, () -> plugin.cosmetics().reapply(p));
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        plugin.cosmetics().sweep(e.getPlayer());
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent e) {
        e.getDrops().removeIf(plugin.cosmetics()::isHat);
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent e) {
        Player p = e.getPlayer();
        Bukkit.getScheduler().runTask(plugin, () -> plugin.cosmetics().reapply(p));
    }

    @EventHandler(ignoreCancelled = true)
    public void onClick(InventoryClickEvent e) {
        CosmeticManager cm = plugin.cosmetics();
        if (cm.isHat(e.getCurrentItem()) || cm.isHat(e.getCursor())) {
            e.setCancelled(true);
            if (e.getWhoClicked() instanceof Player p) {
                p.sendActionBar(plugin.parse("<gray>Use <white>/fair hat off</white> to take your hat off."));
            }
        }
    }

    /** Stops right-click-equipping a helmet from swapping your hat out into your hand. */
    @EventHandler
    public void onInteract(PlayerInteractEvent e) {
        if (e.getAction() != Action.RIGHT_CLICK_AIR && e.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        ItemStack inHand = e.getItem();
        if (inHand == null || inHand.getType().getEquipmentSlot() != EquipmentSlot.HEAD) return;
        if (!plugin.cosmetics().isHat(e.getPlayer().getInventory().getHelmet())) return;
        e.setCancelled(true);
        e.getPlayer().sendActionBar(plugin.parse("<gray>Take your hat off first: <white>/fair hat off"));
    }
}
