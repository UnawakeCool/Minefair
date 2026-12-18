package dev.minefair;

import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerBucketFillEvent;

/** Keeps visitors from wrecking the fair; exhibitors can only build in their own booth. */
public final class ProtectionListener implements Listener {

    private final Minefair plugin;

    public ProtectionListener(Minefair plugin) {
        this.plugin = plugin;
    }

    private boolean inProtectedWorld(Location loc) {
        return loc.getWorld() != null
                && plugin.getConfig().getStringList("protected-worlds").contains(loc.getWorld().getName());
    }

    private boolean allowed(Player p, Location loc) {
        if (p.hasPermission("minefair.admin")) return true;
        Booth b = plugin.booths().at(loc);
        if (b != null) return b.canBuild(p.getUniqueId());
        return !inProtectedWorld(loc);
    }

    private void deny(Player p) {
        p.sendActionBar(plugin.parse("<red>You can only build inside a booth you own or are trusted in."));
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent e) {
        if (!allowed(e.getPlayer(), e.getBlock().getLocation())) {
            e.setCancelled(true);
            deny(e.getPlayer());
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent e) {
        if (!allowed(e.getPlayer(), e.getBlockPlaced().getLocation())) {
            e.setCancelled(true);
            deny(e.getPlayer());
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBucketEmpty(PlayerBucketEmptyEvent e) {
        if (!allowed(e.getPlayer(), e.getBlock().getLocation())) {
            e.setCancelled(true);
            deny(e.getPlayer());
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBucketFill(PlayerBucketFillEvent e) {
        if (!allowed(e.getPlayer(), e.getBlock().getLocation())) {
            e.setCancelled(true);
            deny(e.getPlayer());
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onExplode(EntityExplodeEvent e) {
        e.blockList().removeIf(b -> plugin.booths().at(b.getLocation()) != null || inProtectedWorld(b.getLocation()));
    }
}
