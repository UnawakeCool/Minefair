package dev.minefair;

import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.scheduler.BukkitTask;

import java.io.File;
import java.io.IOException;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class EventManager implements Listener {

    private static final Pattern CLOCK = Pattern.compile("(\\d{1,2}):(\\d{2})");
    private static final Pattern RELATIVE = Pattern.compile("(\\d+)([mh])");

    private final Minefair plugin;
    private final File file;
    private final Map<String, FairEvent> events = new LinkedHashMap<>();
    private final Map<String, BossBar> bars = new HashMap<>();
    private BukkitTask task;

    public EventManager(Minefair plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "events.yml");
    }

    // ---- lifecycle ---------------------------------------------------------

    public void start() {
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 20L, 20L);
    }

    public void stop() {
        if (task != null) task.cancel();
        for (BossBar bar : bars.values()) Bukkit.getServer().hideBossBar(bar);
        bars.clear();
    }

    // ---- persistence -------------------------------------------------------

    public void load() {
        events.clear();
        if (!file.exists()) return;
        YamlConfiguration yml = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection root = yml.getConfigurationSection("events");
        if (root == null) return;
        long now = System.currentTimeMillis();
        for (String key : root.getKeys(false)) {
            ConfigurationSection s = root.getConfigurationSection(key);
            if (s == null) continue;
            FairEvent e = new FairEvent(s.getString("id", key), s.getString("title", key),
                    s.getLong("start"), s.getInt("duration", 30), Spot.readFrom(s.getConfigurationSection("spot")));
            if (now >= e.endMillis()) continue; // already over
            prime(e, now);
            events.put(e.getKey(), e);
        }
    }

    private void save() {
        YamlConfiguration yml = new YamlConfiguration();
        for (FairEvent e : events.values()) {
            String p = "events." + e.getKey();
            yml.set(p + ".id", e.getId());
            yml.set(p + ".title", e.getTitle());
            yml.set(p + ".start", e.startMillis());
            yml.set(p + ".duration", e.getDurationMinutes());
            if (e.getSpot() != null) e.getSpot().writeTo(yml.createSection(p + ".spot"));
        }
        try {
            plugin.getDataFolder().mkdirs();
            yml.save(file);
        } catch (IOException ex) {
            plugin.getLogger().severe("Could not save events.yml: " + ex.getMessage());
        }
    }

    // ---- API ---------------------------------------------------------------

    public FairEvent get(String id) {
        return id == null ? null : events.get(id.toLowerCase(Locale.ROOT));
    }

    public List<FairEvent> sorted() {
        List<FairEvent> list = new ArrayList<>(events.values());
        list.sort(Comparator.comparingLong(FairEvent::startMillis));
        return list;
    }

    public void add(FairEvent e) {
        prime(e, System.currentTimeMillis());
        events.put(e.getKey(), e);
        save();
    }

    public void remove(FairEvent e) {
        BossBar bar = bars.remove(e.getKey());
        if (bar != null) Bukkit.getServer().hideBossBar(bar);
        events.remove(e.getKey());
        save();
    }

    /** Accepts "HH:mm" (next occurrence), or relative "15m" / "2h". Returns null if invalid. */
    public Long parseStart(String input) {
        String in = input.toLowerCase(Locale.ROOT);
        try {
            Matcher clock = CLOCK.matcher(in);
            if (clock.matches()) {
                LocalTime t = LocalTime.of(Integer.parseInt(clock.group(1)), Integer.parseInt(clock.group(2)));
                ZonedDateTime now = ZonedDateTime.now(plugin.zone());
                ZonedDateTime when = now.with(t);
                if (!when.isAfter(now)) when = when.plusDays(1);
                return when.toInstant().toEpochMilli();
            }
            Matcher rel = RELATIVE.matcher(in);
            if (rel.matches()) {
                long amount = Long.parseLong(rel.group(1));
                long ms = rel.group(2).equals("h") ? amount * 3_600_000L : amount * 60_000L;
                return System.currentTimeMillis() + ms;
            }
        } catch (RuntimeException ex) {
            return null;
        }
        return null;
    }

    public String clock(long millis) {
        return DateTimeFormatter.ofPattern("HH:mm").format(Instant.ofEpochMilli(millis).atZone(plugin.zone()));
    }

    public static String relative(long ms) {
        long mins = Math.max(0, ms) / 60_000L;
        if (mins < 1) return "under 1m";
        if (mins < 60) return mins + "m";
        return (mins / 60) + "h " + String.format("%02d", mins % 60) + "m";
    }

    // ---- ticking -----------------------------------------------------------

    private List<Integer> reminderMinutes() {
        return plugin.getConfig().getIntegerList("events.reminders-minutes");
    }

    /** Marks reminders that have already passed so they don't all fire at once. */
    private void prime(FairEvent e, long now) {
        if (now >= e.startMillis()) {
            e.setStarted(true);
            return;
        }
        for (int m : reminderMinutes()) {
            if (e.startMillis() - now <= m * 60_000L) e.getReminded().add(m);
        }
    }

    private void tick() {
        long now = System.currentTimeMillis();
        for (FairEvent e : new ArrayList<>(events.values())) {
            if (now >= e.endMillis()) {
                finish(e);
                continue;
            }
            if (now >= e.startMillis()) {
                if (!e.isStarted()) begin(e);
                updateBar(e, now);
                continue;
            }
            long until = e.startMillis() - now;
            Integer fire = null;
            for (int m : reminderMinutes()) {
                if (until <= m * 60_000L && e.getReminded().add(m)) {
                    if (fire == null || m < fire) fire = m;
                }
            }
            if (fire != null) remind(e, fire);
        }
    }

    private String teleportTag(FairEvent e) {
        return "<click:run_command:'/fair event tp " + e.getKey() + "'>"
                + "<hover:show_text:'<gray>Click to teleport'><aqua>[teleport]</aqua></hover></click>";
    }

    private void remind(FairEvent e, int minutes) {
        Bukkit.getServer().sendMessage(plugin.prefixed(
                "<yellow><title></yellow> <gray>starts in</gray> <white>" + minutes + " minute" + (minutes == 1 ? "" : "s")
                        + "</white><gray>!</gray> " + teleportTag(e),
                Placeholder.unparsed("title", e.getTitle())));
        Bukkit.getServer().playSound(plugin.sound("sounds.reminder", "block.note_block.bell"));
    }

    private void begin(FairEvent e) {
        e.setStarted(true);
        Bukkit.getServer().sendMessage(plugin.prefixed(
                "<gold><bold>NOW LIVE:</bold></gold> <white><title></white> " + teleportTag(e),
                Placeholder.unparsed("title", e.getTitle())));
        Bukkit.getServer().showTitle(Title.title(
                plugin.parse("<gold><bold>NOW LIVE</bold>"),
                plugin.parse("<white><title>", Placeholder.unparsed("title", e.getTitle()))));
        Bukkit.getServer().playSound(plugin.sound("sounds.event-start", "entity.player.levelup"));
    }

    private void finish(FairEvent e) {
        Bukkit.getServer().sendMessage(plugin.prefixed("<gray><title> has ended. Thanks for coming!",
                Placeholder.unparsed("title", e.getTitle())));
        remove(e);
    }

    private BossBar barFor(FairEvent e) {
        return bars.computeIfAbsent(e.getKey(), k -> {
            BossBar bar = BossBar.bossBar(Component.text(e.getTitle()), 1f, BossBar.Color.YELLOW, BossBar.Overlay.PROGRESS);
            Bukkit.getServer().showBossBar(bar);
            return bar;
        });
    }

    private void updateBar(FairEvent e, long now) {
        BossBar bar = barFor(e);
        long left = Math.max(0, e.endMillis() - now);
        float progress = left / (float) (e.getDurationMinutes() * 60_000L);
        bar.progress(Math.min(1f, Math.max(0f, progress)));
        bar.name(plugin.parse("<gold><bold>LIVE</bold></gold> <white><title></white> <gray>— <left> left</gray>",
                Placeholder.unparsed("title", e.getTitle()),
                Placeholder.unparsed("left", relative(left))));
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        for (BossBar bar : bars.values()) event.getPlayer().showBossBar(bar);
    }
}
