package dev.minefair;

import net.kyori.adventure.key.Key;
import net.kyori.adventure.sound.Sound;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.command.PluginCommand;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.time.ZoneId;
import java.util.UUID;

public final class Minefair extends JavaPlugin {

    private static final MiniMessage MM = MiniMessage.miniMessage();

    private BoothManager booths;
    private EventManager events;
    private PassportManager passports;
    private EconomyManager economy;
    private CosmeticManager cosmetics;
    private ShopGui shop;

    @Override
    public void onEnable() {
        saveDefaultConfig();

        booths = new BoothManager(this);
        events = new EventManager(this);
        passports = new PassportManager(this);
        economy = new EconomyManager(this);
        cosmetics = new CosmeticManager(this);
        shop = new ShopGui(this);

        booths.load();
        events.load();
        passports.load();
        economy.load();
        cosmetics.loadCatalog();
        cosmetics.load();

        getServer().getPluginManager().registerEvents(new ProtectionListener(this), this);
        getServer().getPluginManager().registerEvents(new BoothListener(this), this);
        getServer().getPluginManager().registerEvents(new CosmeticListener(this), this);
        getServer().getPluginManager().registerEvents(events, this);
        getServer().getPluginManager().registerEvents(shop, this);

        FairCommand command = new FairCommand(this);
        for (String name : new String[]{"fair", "coins"}) {
            PluginCommand pc = getCommand(name);
            if (pc != null) {
                pc.setExecutor(command);
                pc.setTabCompleter(command);
            }
        }

        events.start();
        economy.start();
        getLogger().info("Minefair enabled: " + booths.all().size() + " booths, " + events.sorted().size() + " events, "
                + cosmetics.hats().size() + " hats, " + cosmetics.emotes().size() + " emotes.");
    }

    @Override
    public void onDisable() {
        if (events != null) events.stop();
        if (cosmetics != null) {
            for (Player p : Bukkit.getOnlinePlayers()) cosmetics.sweep(p);
        }
        if (economy != null) economy.stop();
    }

    public BoothManager booths() { return booths; }
    public EventManager events() { return events; }
    public PassportManager passports() { return passports; }
    public EconomyManager economy() { return economy; }
    public CosmeticManager cosmetics() { return cosmetics; }
    public ShopGui shop() { return shop; }

    // ---- messaging helpers -------------------------------------------------

    public Component parse(String template, TagResolver... resolvers) {
        return MM.deserialize(template, resolvers);
    }

    public Component prefixed(String template, TagResolver... resolvers) {
        return MM.deserialize(getConfig().getString("prefix", "") + template, resolvers);
    }

    public void send(CommandSender to, String template, TagResolver... resolvers) {
        to.sendMessage(prefixed(template, resolvers));
    }

    /** Returns null if the key is blank or invalid. */
    public Sound soundKey(String raw) {
        if (raw == null || raw.isBlank()) return null;
        try {
            return Sound.sound(Key.key(raw), Sound.Source.MASTER, 1f, 1f);
        } catch (Exception ex) {
            return null;
        }
    }

    public Sound sound(String configPath, String fallback) {
        Sound s = soundKey(getConfig().getString(configPath, fallback));
        return s != null ? s : soundKey(fallback);
    }

    public String nameOf(UUID id) {
        String n = Bukkit.getOfflinePlayer(id).getName();
        return n == null ? "unknown" : n;
    }

    public ZoneId zone() {
        String id = getConfig().getString("timezone", "");
        try {
            return id.isBlank() ? ZoneId.systemDefault() : ZoneId.of(id);
        } catch (Exception ex) {
            return ZoneId.systemDefault();
        }
    }
}
