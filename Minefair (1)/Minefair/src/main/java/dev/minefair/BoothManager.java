package dev.minefair;

import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.util.*;

public final class BoothManager {

    private final Minefair plugin;
    private final File file;
    private final Map<String, Booth> booths = new LinkedHashMap<>();

    public BoothManager(Minefair plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "booths.yml");
    }

    public void load() {
        booths.clear();
        if (!file.exists()) return;
        YamlConfiguration yml = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection root = yml.getConfigurationSection("booths");
        if (root == null) return;

        for (String key : root.getKeys(false)) {
            ConfigurationSection s = root.getConfigurationSection(key);
            if (s == null) continue;
            List<Integer> min = s.getIntegerList("min");
            List<Integer> max = s.getIntegerList("max");
            if (min.size() != 3 || max.size() != 3) continue;

            Booth b = new Booth(s.getString("name", key), s.getString("world", ""),
                    min.get(0), min.get(1), min.get(2), max.get(0), max.get(1), max.get(2));
            b.setOwner(parseUuid(s.getString("owner")));
            for (String m : s.getStringList("members")) {
                UUID id = parseUuid(m);
                if (id != null) b.getMembers().add(id);
            }
            b.setDescription(s.getString("description", ""));
            b.setSpawn(Spot.readFrom(s.getConfigurationSection("spawn")));
            booths.put(b.getKey(), b);
        }
    }

    public void save() {
        YamlConfiguration yml = new YamlConfiguration();
        for (Booth b : booths.values()) {
            String p = "booths." + b.getKey();
            yml.set(p + ".name", b.getName());
            yml.set(p + ".world", b.getWorld());
            yml.set(p + ".min", Arrays.stream(b.getMin()).boxed().toList());
            yml.set(p + ".max", Arrays.stream(b.getMax()).boxed().toList());
            yml.set(p + ".owner", b.getOwner() == null ? null : b.getOwner().toString());
            yml.set(p + ".members", b.getMembers().stream().map(UUID::toString).toList());
            yml.set(p + ".description", b.getDescription());
            if (b.getSpawn() != null) b.getSpawn().writeTo(yml.createSection(p + ".spawn"));
        }
        try {
            plugin.getDataFolder().mkdirs();
            yml.save(file);
        } catch (IOException ex) {
            plugin.getLogger().severe("Could not save booths.yml: " + ex.getMessage());
        }
    }

    /** Returns null if the new booth would overlap an existing one. */
    public Booth create(String name, Location a, Location b, Location spawn) {
        World w = a.getWorld();
        int y1 = a.getBlockY();
        int y2 = b.getBlockY();
        if (plugin.getConfig().getBoolean("booths.expand-vertical", true)) {
            y1 = w.getMinHeight();
            y2 = w.getMaxHeight() - 1;
        }
        Booth booth = new Booth(name, w.getName(), a.getBlockX(), y1, a.getBlockZ(), b.getBlockX(), y2, b.getBlockZ());
        for (Booth other : booths.values()) {
            if (other.overlaps(booth)) return null;
        }
        booth.setSpawn(Spot.of(spawn));
        booths.put(booth.getKey(), booth);
        save();
        return booth;
    }

    public void delete(Booth b) {
        booths.remove(b.getKey());
        save();
    }

    public Booth get(String name) {
        return name == null ? null : booths.get(name.toLowerCase(Locale.ROOT));
    }

    public Booth at(Location l) {
        for (Booth b : booths.values()) {
            if (b.contains(l)) return b;
        }
        return null;
    }

    public List<Booth> ownedBy(UUID id) {
        List<Booth> out = new ArrayList<>();
        for (Booth b : booths.values()) {
            if (id.equals(b.getOwner())) out.add(b);
        }
        return out;
    }

    public Collection<Booth> all() {
        return Collections.unmodifiableCollection(booths.values());
    }

    private static UUID parseUuid(String s) {
        if (s == null) return null;
        try {
            return UUID.fromString(s);
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }
}
