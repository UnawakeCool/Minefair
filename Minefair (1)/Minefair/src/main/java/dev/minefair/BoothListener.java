package dev.minefair;

import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import org.bukkit.Location;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/** Shows booth info when you walk in and hands out passport stamps. */
public final class BoothListener implements Listener {

    private final Minefair plugin;
    private final Map<UUID, String> inside = new HashMap<>();
    private final Map<String, Long> lastPaid = new HashMap<>(); // "uuid:booth" -> millis

    public BoothListener(Minefair plugin) {
        this.plugin = plugin;
    }

    // PlayerTeleportEvent extends PlayerMoveEvent, so teleports are covered too.
    @EventHandler(ignoreCancelled = true)
    public void onMove(PlayerMoveEvent e) {
        Location from = e.getFrom();
        Location to = e.getTo();
        if (to == null) return;
        if (from.getBlockX() == to.getBlockX() && from.getBlockY() == to.getBlockY()
                && from.getBlockZ() == to.getBlockZ() && Objects.equals(from.getWorld(), to.getWorld())) {
            return;
        }

        Player p = e.getPlayer();
        Booth booth = plugin.booths().at(to);
        String key = booth == null ? null : booth.getKey();
        if (Objects.equals(inside.get(p.getUniqueId()), key)) return;

        if (key == null) inside.remove(p.getUniqueId());
        else inside.put(p.getUniqueId(), key);

        if (booth != null) enter(p, booth);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        inside.remove(e.getPlayer().getUniqueId());
    }

    private void enter(Player p, Booth b) {
        if (b.getOwner() == null) {
            p.sendActionBar(plugin.parse("<gray>Vacant booth <white><name></white> <dark_gray>—</dark_gray> <gray>/fair booth claim <name>",
                    Placeholder.unparsed("name", b.getName())));
            return;
        }

        String desc = b.getDescription();
        p.sendActionBar(plugin.parse(
                "<gold><name></gold> <gray>by</gray> <white><owner></white>" + (desc.isEmpty() ? "" : " <dark_gray>·</dark_gray> <gray><desc></gray>"),
                Placeholder.unparsed("name", b.getName()),
                Placeholder.unparsed("owner", plugin.nameOf(b.getOwner())),
                Placeholder.unparsed("desc", desc)));

        UUID id = p.getUniqueId();
        if (b.canBuild(id)) return; // no stamps or coins for your own booth

        PassportManager passports = plugin.passports();
        EconomyManager eco = plugin.economy();
        FileConfiguration cfg = plugin.getConfig();
        String paidKey = id + ":" + b.getKey();
        long now = System.currentTimeMillis();

        if (passports.stamp(id, b)) {
            long coins = cfg.getLong("economy.first-visit-reward", 10);
            if (coins > 0) eco.add(id, coins);
            lastPaid.put(paidKey, now);
            int have = passports.validStamps(id).size();
            plugin.send(p, "<green>✔ Stamp collected:</green> <white><name></white> <gray>(" + have + "/" + passports.required() + ")</gray>"
                            + (coins > 0 ? " <gold>+" + eco.format(coins) + "</gold>" : ""),
                    Placeholder.unparsed("name", b.getName()));
            p.playSound(plugin.sound("sounds.stamp", "entity.experience_orb.pickup"));
            passports.checkAndReward(p);
            return;
        }

        // Returning visitor: small reward, once per cooldown per booth
        long coins = cfg.getLong("economy.revisit-reward", 1);
        if (coins <= 0) return;
        long cooldown = cfg.getLong("economy.revisit-cooldown-minutes", 30) * 60_000L;
        Long last = lastPaid.get(paidKey);
        if (last != null && now - last < cooldown) return;
        lastPaid.put(paidKey, now);
        eco.add(id, coins);
        plugin.send(p, "<gold>+" + eco.format(coins) + "</gold> <gray>for visiting <white><name></white> again",
                Placeholder.unparsed("name", b.getName()));
    }
}
