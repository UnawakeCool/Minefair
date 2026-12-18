package dev.minefair;

import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.scheduler.BukkitTask;

import java.io.File;
import java.io.IOException;
import java.util.*;

/** Craftcoin balances. Saved every 30 seconds when changed, and on shutdown. */
public final class EconomyManager {

    private final Minefair plugin;
    private final File file;
    private final Map<UUID, Long> balances = new HashMap<>();
    private boolean dirty;
    private BukkitTask task;

    public EconomyManager(Minefair plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "balances.yml");
    }

    public void load() {
        balances.clear();
        if (!file.exists()) return;
        YamlConfiguration yml = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection s = yml.getConfigurationSection("balances");
        if (s == null) return;
        for (String key : s.getKeys(false)) {
            try {
                balances.put(UUID.fromString(key), s.getLong(key));
            } catch (IllegalArgumentException ignored) {
                // skip malformed entry
            }
        }
    }

    public void start() {
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::flush, 600L, 600L);
    }

    public void stop() {
        if (task != null) task.cancel();
        flush();
    }

    public void flush() {
        if (!dirty) return;
        YamlConfiguration yml = new YamlConfiguration();
        for (Map.Entry<UUID, Long> e : balances.entrySet()) {
            yml.set("balances." + e.getKey(), e.getValue());
        }
        try {
            plugin.getDataFolder().mkdirs();
            yml.save(file);
            dirty = false;
        } catch (IOException ex) {
            plugin.getLogger().severe("Could not save balances.yml: " + ex.getMessage());
        }
    }

    public long balance(UUID id) {
        return balances.getOrDefault(id, 0L);
    }

    public void set(UUID id, long amount) {
        balances.put(id, Math.max(0L, amount));
        dirty = true;
    }

    public long add(UUID id, long amount) {
        long updated = Math.max(0L, balance(id) + amount);
        set(id, updated);
        return updated;
    }

    /** Returns false (and changes nothing) if the player can't afford it. */
    public boolean take(UUID id, long amount) {
        if (balance(id) < amount) return false;
        set(id, balance(id) - amount);
        return true;
    }

    public List<Map.Entry<UUID, Long>> top(int n) {
        return balances.entrySet().stream()
                .filter(e -> e.getValue() > 0)
                .sorted(Map.Entry.<UUID, Long>comparingByValue().reversed())
                .limit(n)
                .toList();
    }

    /** Plain text like "1 Craftcoin" or "50 Craftcoins". */
    public String format(long amount) {
        String plural = plugin.getConfig().getString("economy.currency-name", "Craftcoins");
        String singular = plugin.getConfig().getString("economy.currency-name-singular", "Craftcoin");
        return amount + " " + (amount == 1 ? singular : plural);
    }
}
