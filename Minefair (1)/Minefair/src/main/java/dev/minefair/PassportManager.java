package dev.minefair;

import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;

import java.io.File;
import java.io.IOException;
import java.util.*;

/** Tracks which booths each visitor has collected a stamp from. */
public final class PassportManager {

    private final Minefair plugin;
    private final File file;
    private final Map<UUID, LinkedHashSet<String>> stamps = new HashMap<>();
    private final Set<UUID> rewarded = new HashSet<>();

    public PassportManager(Minefair plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "passports.yml");
    }

    public void load() {
        stamps.clear();
        rewarded.clear();
        if (!file.exists()) return;
        YamlConfiguration yml = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection players = yml.getConfigurationSection("players");
        if (players != null) {
            for (String id : players.getKeys(false)) {
                try {
                    stamps.put(UUID.fromString(id), new LinkedHashSet<>(players.getStringList(id)));
                } catch (IllegalArgumentException ignored) {
                    // skip malformed entry
                }
            }
        }
        for (String id : yml.getStringList("rewarded")) {
            try {
                rewarded.add(UUID.fromString(id));
            } catch (IllegalArgumentException ignored) {
                // skip malformed entry
            }
        }
    }

    private void save() {
        YamlConfiguration yml = new YamlConfiguration();
        for (Map.Entry<UUID, LinkedHashSet<String>> e : stamps.entrySet()) {
            yml.set("players." + e.getKey(), new ArrayList<>(e.getValue()));
        }
        yml.set("rewarded", rewarded.stream().map(UUID::toString).toList());
        try {
            plugin.getDataFolder().mkdirs();
            yml.save(file);
        } catch (IOException ex) {
            plugin.getLogger().severe("Could not save passports.yml: " + ex.getMessage());
        }
    }

    public int required() {
        return plugin.getConfig().getInt("passport.stamps-required", 3);
    }

    /** Stamps for booths that still exist. */
    public List<Booth> validStamps(UUID id) {
        List<Booth> out = new ArrayList<>();
        for (String key : stamps.getOrDefault(id, new LinkedHashSet<>())) {
            Booth b = plugin.booths().get(key);
            if (b != null) out.add(b);
        }
        return out;
    }

    /** Returns true if this was a new stamp. */
    public boolean stamp(UUID id, Booth booth) {
        boolean added = stamps.computeIfAbsent(id, k -> new LinkedHashSet<>()).add(booth.getKey());
        if (added) save();
        return added;
    }

    public void checkAndReward(Player p) {
        int need = required();
        UUID id = p.getUniqueId();
        if (need <= 0 || rewarded.contains(id) || validStamps(id).size() < need) return;

        rewarded.add(id);
        save();
        plugin.send(p, plugin.getConfig().getString("passport.reward-message", "<gold>Passport complete!"));
        long coins = plugin.getConfig().getLong("passport.reward-coins", 50);
        if (coins > 0) {
            plugin.economy().add(id, coins);
            plugin.send(p, "<gold>+" + plugin.economy().format(coins) + "</gold> <gray>for completing your passport!");
        }
        for (String cmd : plugin.getConfig().getStringList("passport.reward-commands")) {
            Bukkit.dispatchCommand(Bukkit.getConsoleSender(), cmd.replace("%player%", p.getName()));
        }
    }
}
