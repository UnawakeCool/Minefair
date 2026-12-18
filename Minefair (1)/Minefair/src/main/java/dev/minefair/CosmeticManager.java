package dev.minefair;

import net.kyori.adventure.sound.Sound;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.LeatherArmorMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitRunnable;

import java.io.File;
import java.io.IOException;
import java.util.*;

/** Hats and emotes: the catalog (from config), who owns what, and how they work. */
public final class CosmeticManager {

    public record Hat(String id, String name, Material material, Integer color, long price) {}

    public record Emote(String id, String name, Material icon, long price, String message,
                        String animation, int repeat, Particle particle, int particleCount, String sound) {}

    private static final class PlayerData {
        final Set<String> hats = new LinkedHashSet<>();
        final Set<String> emotes = new LinkedHashSet<>();
        String equipped;
    }

    private final Minefair plugin;
    private final File file;
    private final NamespacedKey hatKey;
    private final Map<String, Hat> hats = new LinkedHashMap<>();
    private final Map<String, Emote> emotes = new LinkedHashMap<>();
    private final Map<UUID, PlayerData> players = new HashMap<>();
    private final Map<UUID, Long> lastEmote = new HashMap<>();

    public CosmeticManager(Minefair plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "cosmetics.yml");
        this.hatKey = new NamespacedKey(plugin, "hat");
    }

    // ---- catalog -----------------------------------------------------------

    public void loadCatalog() {
        hats.clear();
        emotes.clear();

        ConfigurationSection hs = plugin.getConfig().getConfigurationSection("hats");
        if (hs != null) {
            for (String raw : hs.getKeys(false)) {
                ConfigurationSection s = hs.getConfigurationSection(raw);
                if (s == null) continue;
                Material m = Material.matchMaterial(s.getString("material", ""));
                if (m == null || !m.isItem()) {
                    plugin.getLogger().warning("Hat '" + raw + "' has an invalid material; skipped.");
                    continue;
                }
                Integer color = null;
                String hex = s.getString("color", "");
                if (hex.matches("#[0-9a-fA-F]{6}")) color = Integer.parseInt(hex.substring(1), 16);
                String id = raw.toLowerCase(Locale.ROOT);
                hats.put(id, new Hat(id, s.getString("name", raw), m, color, Math.max(0L, s.getLong("price", 0))));
            }
        }

        ConfigurationSection es = plugin.getConfig().getConfigurationSection("emotes");
        if (es != null) {
            for (String raw : es.getKeys(false)) {
                ConfigurationSection s = es.getConfigurationSection(raw);
                if (s == null) continue;
                Material icon = Material.matchMaterial(s.getString("icon", "PAPER"));
                if (icon == null || !icon.isItem()) icon = Material.PAPER;
                Particle particle = null;
                String ps = s.getString("particle", "");
                if (!ps.isBlank()) {
                    try {
                        particle = Particle.valueOf(ps.toUpperCase(Locale.ROOT));
                    } catch (IllegalArgumentException ex) {
                        plugin.getLogger().warning("Emote '" + raw + "' has an unknown particle '" + ps + "'.");
                    }
                }
                String id = raw.toLowerCase(Locale.ROOT);
                emotes.put(id, new Emote(id, s.getString("name", raw), icon, Math.max(0L, s.getLong("price", 0)),
                        s.getString("message", "<gray>* <white><player></white> " + raw + "s *"),
                        s.getString("animation", "NONE").toUpperCase(Locale.ROOT),
                        Math.max(1, s.getInt("repeat", 3)), particle,
                        Math.max(0, s.getInt("particle-count", 0)), s.getString("sound", "")));
            }
        }
    }

    public Collection<Hat> hats() { return Collections.unmodifiableCollection(hats.values()); }
    public Collection<Emote> emotes() { return Collections.unmodifiableCollection(emotes.values()); }
    public Hat hat(String id) { return id == null ? null : hats.get(id.toLowerCase(Locale.ROOT)); }
    public Emote emote(String id) { return id == null ? null : emotes.get(id.toLowerCase(Locale.ROOT)); }

    // ---- ownership & persistence ------------------------------------------

    private PlayerData pd(UUID id) {
        return players.computeIfAbsent(id, k -> new PlayerData());
    }

    public boolean owns(UUID id, Hat hat) {
        return hat.price() == 0 || pd(id).hats.contains(hat.id());
    }

    public boolean owns(UUID id, Emote emote) {
        return emote.price() == 0 || pd(id).emotes.contains(emote.id());
    }

    public List<String> ownedHatIds(UUID id) {
        return hats.values().stream().filter(h -> owns(id, h)).map(Hat::id).toList();
    }

    public List<String> ownedEmoteIds(UUID id) {
        return emotes.values().stream().filter(e -> owns(id, e)).map(Emote::id).toList();
    }

    public String equipped(UUID id) {
        return pd(id).equipped;
    }

    public void load() {
        players.clear();
        if (!file.exists()) return;
        YamlConfiguration yml = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection root = yml.getConfigurationSection("players");
        if (root == null) return;
        for (String key : root.getKeys(false)) {
            ConfigurationSection s = root.getConfigurationSection(key);
            if (s == null) continue;
            try {
                PlayerData d = new PlayerData();
                d.hats.addAll(s.getStringList("hats"));
                d.emotes.addAll(s.getStringList("emotes"));
                d.equipped = s.getString("equipped");
                players.put(UUID.fromString(key), d);
            } catch (IllegalArgumentException ignored) {
                // skip malformed entry
            }
        }
    }

    private void save() {
        YamlConfiguration yml = new YamlConfiguration();
        for (Map.Entry<UUID, PlayerData> e : players.entrySet()) {
            String p = "players." + e.getKey();
            yml.set(p + ".hats", new ArrayList<>(e.getValue().hats));
            yml.set(p + ".emotes", new ArrayList<>(e.getValue().emotes));
            yml.set(p + ".equipped", e.getValue().equipped);
        }
        try {
            plugin.getDataFolder().mkdirs();
            yml.save(file);
        } catch (IOException ex) {
            plugin.getLogger().severe("Could not save cosmetics.yml: " + ex.getMessage());
        }
    }

    // ---- buying ------------------------------------------------------------

    public boolean buy(Player p, Hat hat) {
        return purchase(p, hat.price(), hat.name(), pd(p.getUniqueId()).hats, hat.id());
    }

    public boolean buy(Player p, Emote emote) {
        return purchase(p, emote.price(), emote.name(), pd(p.getUniqueId()).emotes, emote.id());
    }

    private boolean purchase(Player p, long price, String name, Set<String> owned, String id) {
        EconomyManager eco = plugin.economy();
        UUID uuid = p.getUniqueId();
        if (!eco.take(uuid, price)) {
            plugin.send(p, "<red>You need <white>" + eco.format(price) + "</white> for <white><n></white> — you have <white>"
                    + eco.format(eco.balance(uuid)) + "</white>.", Placeholder.unparsed("n", name));
            return false;
        }
        owned.add(id);
        save();
        plugin.send(p, "<green>Purchased <white><n></white> for <gold>" + eco.format(price) + "</gold>!",
                Placeholder.unparsed("n", name));
        p.playSound(plugin.sound("sounds.purchase", "entity.villager.yes"));
        return true;
    }

    // ---- hats --------------------------------------------------------------

    /** Builds the hat item. Only the tagged version (worn) is protected from removal. */
    public ItemStack hatItem(Hat hat, boolean tagged) {
        ItemStack item = new ItemStack(hat.material());
        ItemMeta meta = item.getItemMeta();
        meta.displayName(Component.text(hat.name(), NamedTextColor.GOLD).decoration(TextDecoration.ITALIC, false));
        if (hat.color() != null && meta instanceof LeatherArmorMeta leather) {
            leather.setColor(Color.fromRGB(hat.color()));
        }
        meta.setUnbreakable(true);
        meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES);
        if (tagged) meta.getPersistentDataContainer().set(hatKey, PersistentDataType.STRING, hat.id());
        item.setItemMeta(meta);
        return item;
    }

    public boolean isHat(ItemStack item) {
        if (item == null || item.getType().isAir() || !item.hasItemMeta()) return false;
        return item.getItemMeta().getPersistentDataContainer().has(hatKey, PersistentDataType.STRING);
    }

    public boolean equipHat(Player p, Hat hat) {
        ItemStack current = p.getInventory().getHelmet();
        if (current != null && !current.getType().isAir() && !isHat(current)) {
            plugin.send(p, "<red>Take off your helmet first, then try again.");
            return false;
        }
        p.getInventory().setHelmet(hatItem(hat, true));
        pd(p.getUniqueId()).equipped = hat.id();
        save();
        plugin.send(p, "<green>You're now wearing <white><n></white>.", Placeholder.unparsed("n", hat.name()));
        return true;
    }

    public void unequip(Player p) {
        sweep(p);
        pd(p.getUniqueId()).equipped = null;
        save();
    }

    /** Removes every cosmetic hat item from the player's inventory (including the helmet slot). */
    public void sweep(Player p) {
        PlayerInventory inv = p.getInventory();
        ItemStack[] contents = inv.getContents();
        for (int i = 0; i < contents.length; i++) {
            if (isHat(contents[i])) inv.setItem(i, null);
        }
    }

    /** Clears stray hat items, then puts the player's chosen hat back on if the helmet slot is free. */
    public void reapply(Player p) {
        sweep(p);
        PlayerData d = players.get(p.getUniqueId());
        if (d == null || d.equipped == null) return;
        Hat hat = hats.get(d.equipped);
        if (hat == null || !owns(p.getUniqueId(), hat)) return;
        ItemStack current = p.getInventory().getHelmet();
        if (current == null || current.getType().isAir()) {
            p.getInventory().setHelmet(hatItem(hat, true));
        }
    }

    // ---- emotes ------------------------------------------------------------

    public void playEmote(Player p, Emote emote) {
        long now = System.currentTimeMillis();
        long cooldown = plugin.getConfig().getLong("cosmetics.emote-cooldown-seconds", 3) * 1000L;
        Long last = lastEmote.get(p.getUniqueId());
        if (last != null && now - last < cooldown) {
            p.sendActionBar(plugin.parse("<red>Easy there — wait a moment before your next emote."));
            return;
        }
        lastEmote.put(p.getUniqueId(), now);

        Location loc = p.getLocation();
        double radius = plugin.getConfig().getDouble("cosmetics.emote-radius", 24);
        Component message = plugin.parse(emote.message(), Placeholder.unparsed("player", p.getName()));
        for (Player other : p.getWorld().getPlayers()) {
            if (other.getLocation().distanceSquared(loc) <= radius * radius) other.sendMessage(message);
        }

        Sound sound = plugin.soundKey(emote.sound());
        if (sound != null) p.getWorld().playSound(sound, loc.getX(), loc.getY(), loc.getZ());

        switch (emote.animation()) {
            case "SWING" -> new BukkitRunnable() {
                int count = 0;
                @Override
                public void run() {
                    if (!p.isOnline() || count++ >= emote.repeat()) {
                        cancel();
                        return;
                    }
                    p.swingMainHand();
                }
            }.runTaskTimer(plugin, 0L, 6L);
            case "SPIN" -> new BukkitRunnable() {
                int tick = 0;
                @Override
                public void run() {
                    if (!p.isOnline() || p.isDead() || tick++ >= 40) {
                        cancel();
                        return;
                    }
                    Location l = p.getLocation();
                    p.setRotation(l.getYaw() + 18f, l.getPitch()); // two full turns over 2 seconds
                    if (tick % 5 == 0) particles(p, emote);
                }
            }.runTaskTimer(plugin, 0L, 1L);
            case "JUMP" -> {
                if (p.isOnGround()) p.setVelocity(p.getVelocity().setY(0.55));
                particles(p, emote);
            }
            case "GALLOP" -> new BukkitRunnable() {
                int tick = 0;
                @Override
                public void run() {
                    if (!p.isOnline() || p.isDead() || tick >= 60) {
                        cancel();
                        return;
                    }
                    if (tick % 5 == 0) { // alternate arms like riding an invisible horse
                        if ((tick / 5) % 2 == 0) p.swingMainHand();
                        else p.swingOffHand();
                    }
                    if (tick % 10 == 0) { // bounce on the beat
                        if (p.isOnGround()) p.setVelocity(p.getVelocity().setY(0.35));
                        particles(p, emote);
                        if (tick > 0 && sound != null) {
                            Location l = p.getLocation();
                            p.getWorld().playSound(sound, l.getX(), l.getY(), l.getZ());
                        }
                    }
                    tick++;
                }
            }.runTaskTimer(plugin, 0L, 1L);
            case "DAB" -> new BukkitRunnable() {
                int tick = 0;
                @Override
                public void run() {
                    if (!p.isOnline() || p.isDead() || tick >= 30) {
                        cancel();
                        return;
                    }
                    p.setRotation(p.getLocation().getYaw(), 70f); // head down for a moment
                    if (tick == 0) p.swingMainHand();
                    if (tick == 4) p.swingOffHand();
                    if (tick == 2) particles(p, emote);
                    tick++;
                }
            }.runTaskTimer(plugin, 0L, 1L);
            default -> particles(p, emote);
        }
    }

    private void particles(Player p, Emote emote) {
        if (emote.particle() == null || emote.particleCount() <= 0) return;
        p.getWorld().spawnParticle(emote.particle(), p.getLocation().add(0, 2.1, 0),
                emote.particleCount(), 0.4, 0.3, 0.4, 0.02);
    }
}
