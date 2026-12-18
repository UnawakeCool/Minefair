package dev.minefair;

import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.*;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

public final class FairCommand implements CommandExecutor, TabCompleter {

    private static final Pattern NAME = Pattern.compile("[A-Za-z0-9_-]{1,24}");

    private final Minefair plugin;
    private final Map<UUID, Location> pos1 = new HashMap<>();
    private final Map<UUID, Location> pos2 = new HashMap<>();

    public FairCommand(Minefair plugin) {
        this.plugin = plugin;
    }

    // ---- dispatch ----------------------------------------------------------

    @Override
    public boolean onCommand(CommandSender s, Command c, String label, String[] a) {
        if (c.getName().equalsIgnoreCase("coins")) {
            coins(s, a);
            return true;
        }
        if (a.length == 0 || a[0].equalsIgnoreCase("help")) {
            help(s);
            return true;
        }
        String[] rest = Arrays.copyOfRange(a, 1, a.length);
        switch (a[0].toLowerCase(Locale.ROOT)) {
            case "pos1" -> setPos(s, true);
            case "pos2" -> setPos(s, false);
            case "booth", "b" -> booth(s, rest);
            case "event", "e" -> event(s, rest);
            case "schedule", "s" -> schedule(s);
            case "passport", "p" -> passport(s);
            case "coins", "balance" -> coins(s, rest);
            case "shop", "cosmetics" -> shop(s);
            case "hat" -> hat(s, rest);
            case "emote" -> emote(s, rest);
            case "reload" -> {
                if (!admin(s)) return true;
                plugin.reloadConfig();
                plugin.cosmetics().loadCatalog();
                plugin.send(s, "<green>Config reloaded.");
            }
            default -> plugin.send(s, "<red>Unknown subcommand. Try <white>/fair help</white>.");
        }
        return true;
    }

    private void help(CommandSender s) {
        s.sendMessage(plugin.parse("""
                <gold><bold>Minefair</bold></gold> <gray>— in-game conventions</gray>
                <yellow>/fair schedule</yellow> <gray>– upcoming and live events</gray>
                <yellow>/fair passport</yellow> <gray>– your booth stamps</gray>
                <yellow>/coins</yellow> <gray>– your Craftcoins</gray> <yellow>(pay, top)</yellow>
                <yellow>/fair shop</yellow> <gray>– spend Craftcoins on hats and emotes</gray>
                <yellow>/fair hat [id|off]</yellow> <gray>and</gray> <yellow>/fair emote [id]</yellow> <gray>– use what you own</gray>
                <yellow>/fair booth list|info|tp</yellow> <gray>– browse booths</gray>
                <yellow>/fair booth claim [name]</yellow> <gray>– take a vacant booth</gray>
                <yellow>/fair booth setdesc|setspawn|trust|untrust|release</yellow> <gray>– manage yours</gray>"""));
        if (s.hasPermission("minefair.admin")) {
            s.sendMessage(plugin.parse("""
                    <red>Admin:</red>
                    <yellow>/fair pos1</yellow> <gray>and</gray> <yellow>pos2</yellow> <gray>– mark booth corners</gray>
                    <yellow>/fair booth create|delete|assign [name]</yellow>
                    <yellow>/fair event add [id] [when] [minutes] [title...]</yellow> <gray>– when = 18:30, 15m, 2h</gray>
                    <yellow>/fair event remove|tp [id]</yellow>   <yellow>/fair reload</yellow>
                    <yellow>/coins give|take|set [player] [amount]</yellow>"""));
        }
    }

    // ---- shared helpers ----------------------------------------------------

    private Player player(CommandSender s) {
        if (s instanceof Player p) return p;
        plugin.send(s, "<red>Only players can do that.");
        return null;
    }

    private boolean admin(CommandSender s) {
        if (s.hasPermission("minefair.admin")) return true;
        plugin.send(s, "<red>You don't have permission to do that.");
        return false;
    }

    private boolean canManage(Player p, Booth b) {
        return p.hasPermission("minefair.admin") || p.getUniqueId().equals(b.getOwner());
    }

    private Booth needBooth(CommandSender s, String[] a, int idx) {
        if (a.length <= idx) {
            plugin.send(s, "<red>Please give a booth name.");
            return null;
        }
        Booth b = plugin.booths().get(a[idx]);
        if (b == null) plugin.send(s, "<red>No booth named <white><n></white>.", Placeholder.unparsed("n", a[idx]));
        return b;
    }

    /** The booth you're standing in (if you can manage it), else the only booth you own. */
    private Booth managed(Player p) {
        Booth here = plugin.booths().at(p.getLocation());
        if (here != null && canManage(p, here)) return here;
        List<Booth> mine = plugin.booths().ownedBy(p.getUniqueId());
        if (mine.size() == 1) return mine.get(0);
        plugin.send(p, "<red>Stand inside your booth (or own exactly one) to do that.");
        return null;
    }

    private OfflinePlayer offline(String name) {
        Player online = Bukkit.getPlayerExact(name);
        return online != null ? online : Bukkit.getOfflinePlayerIfCached(name);
    }

    private void setPos(CommandSender s, boolean first) {
        if (!admin(s)) return;
        Player p = player(s);
        if (p == null) return;
        Location l = p.getLocation().getBlock().getLocation();
        (first ? pos1 : pos2).put(p.getUniqueId(), l);
        plugin.send(p, "<green>Corner " + (first ? 1 : 2) + " set to <white>" + l.getBlockX() + ", " + l.getBlockY() + ", " + l.getBlockZ());
    }

    // ---- booths ------------------------------------------------------------

    private void booth(CommandSender s, String[] a) {
        if (a.length == 0) {
            plugin.send(s, "<gray>Try: <white>create, delete, assign, claim, release, tp, list, info, setspawn, setdesc, trust, untrust");
            return;
        }
        switch (a[0].toLowerCase(Locale.ROOT)) {
            case "create" -> boothCreate(s, a);
            case "delete" -> boothDelete(s, a);
            case "assign" -> boothAssign(s, a);
            case "claim" -> boothClaim(s, a);
            case "release" -> boothRelease(s, a);
            case "tp" -> boothTp(s, a);
            case "list" -> boothList(s);
            case "info" -> boothInfo(s, a);
            case "setspawn" -> boothSetSpawn(s);
            case "setdesc" -> boothSetDesc(s, a);
            case "trust" -> boothTrust(s, a, true);
            case "untrust" -> boothTrust(s, a, false);
            default -> plugin.send(s, "<red>Unknown booth command.");
        }
    }

    private void boothCreate(CommandSender s, String[] a) {
        if (!admin(s)) return;
        Player p = player(s);
        if (p == null) return;
        if (a.length < 2 || !NAME.matcher(a[1]).matches()) {
            plugin.send(p, "<red>Usage: /fair booth create [name] <gray>(letters, numbers, - and _ only)");
            return;
        }
        BoothManager bm = plugin.booths();
        if (bm.get(a[1]) != null) {
            plugin.send(p, "<red>A booth with that name already exists.");
            return;
        }
        Location l1 = pos1.get(p.getUniqueId());
        Location l2 = pos2.get(p.getUniqueId());
        if (l1 == null || l2 == null) {
            plugin.send(p, "<red>Set both corners first with <white>/fair pos1</white> and <white>/fair pos2</white>.");
            return;
        }
        if (!Objects.equals(l1.getWorld(), l2.getWorld())) {
            plugin.send(p, "<red>Both corners must be in the same world.");
            return;
        }
        Booth b = bm.create(a[1], l1, l2, p.getLocation());
        if (b == null) {
            plugin.send(p, "<red>That area overlaps an existing booth.");
            return;
        }
        plugin.send(p, "<green>Booth <white><n></white> created. Your position is its teleport point (change with /fair booth setspawn).",
                Placeholder.unparsed("n", b.getName()));
    }

    private void boothDelete(CommandSender s, String[] a) {
        if (!admin(s)) return;
        Booth b = needBooth(s, a, 1);
        if (b == null) return;
        plugin.booths().delete(b);
        plugin.send(s, "<green>Booth <white><n></white> deleted.", Placeholder.unparsed("n", b.getName()));
    }

    private void boothAssign(CommandSender s, String[] a) {
        if (!admin(s)) return;
        Booth b = needBooth(s, a, 1);
        if (b == null) return;
        if (a.length < 3) {
            plugin.send(s, "<red>Usage: /fair booth assign [booth] [player]");
            return;
        }
        Player target = Bukkit.getPlayerExact(a[2]);
        if (target == null) {
            plugin.send(s, "<red>That player needs to be online.");
            return;
        }
        b.setOwner(target.getUniqueId());
        b.getMembers().clear();
        plugin.booths().save();
        plugin.send(s, "<green><n> now owns <white><b></white>.",
                Placeholder.unparsed("n", target.getName()), Placeholder.unparsed("b", b.getName()));
        plugin.send(target, "<green>You've been given the booth <white><b></white>!", Placeholder.unparsed("b", b.getName()));
    }

    private void boothClaim(CommandSender s, String[] a) {
        Player p = player(s);
        if (p == null) return;
        if (!p.hasPermission("minefair.exhibit")) {
            plugin.send(p, "<red>You don't have permission to exhibit.");
            return;
        }
        Booth b = a.length >= 2 ? needBooth(s, a, 1) : plugin.booths().at(p.getLocation());
        if (b == null) {
            if (a.length < 2) plugin.send(p, "<red>Stand in a vacant booth or give its name.");
            return;
        }
        if (b.getOwner() != null) {
            plugin.send(p, "<red>That booth is already taken.");
            return;
        }
        int max = plugin.getConfig().getInt("booths.max-per-player", 1);
        if (max > 0 && !p.hasPermission("minefair.admin") && plugin.booths().ownedBy(p.getUniqueId()).size() >= max) {
            plugin.send(p, "<red>You've reached the booth limit (" + max + "). Release one first.");
            return;
        }
        b.setOwner(p.getUniqueId());
        plugin.booths().save();
        plugin.send(p, "<green>You now own <white><n></white>! Use <white>/fair booth setdesc</white> to describe it.",
                Placeholder.unparsed("n", b.getName()));
    }

    private void boothRelease(CommandSender s, String[] a) {
        Player p = player(s);
        if (p == null) return;
        Booth b = a.length >= 2 ? needBooth(s, a, 1) : managed(p);
        if (b == null) return;
        if (!canManage(p, b)) {
            plugin.send(p, "<red>That's not your booth.");
            return;
        }
        b.setOwner(null);
        b.getMembers().clear();
        b.setDescription("");
        plugin.booths().save();
        plugin.send(p, "<green>Booth <white><n></white> released.", Placeholder.unparsed("n", b.getName()));
    }

    private void boothTp(CommandSender s, String[] a) {
        Player p = player(s);
        if (p == null) return;
        Booth b = needBooth(s, a, 1);
        if (b == null) return;
        Location l = b.getSpawn() == null ? null : b.getSpawn().toLocation();
        if (l == null) {
            plugin.send(p, "<red>That booth's world isn't loaded.");
            return;
        }
        p.teleport(l);
        plugin.send(p, "<green>Welcome to <white><n></white>!", Placeholder.unparsed("n", b.getName()));
    }

    private void boothList(CommandSender s) {
        Collection<Booth> all = plugin.booths().all();
        if (all.isEmpty()) {
            plugin.send(s, "<gray>No booths have been set up yet.");
            return;
        }
        s.sendMessage(plugin.parse("<gold><bold>Booths</bold></gold> <gray>(" + all.size() + ")"));
        for (Booth b : all) {
            String owner = b.getOwner() == null ? "vacant" : plugin.nameOf(b.getOwner());
            s.sendMessage(plugin.parse(
                    "<click:run_command:'/fair booth tp " + b.getName() + "'><hover:show_text:'<gray>Click to teleport'><yellow>"
                            + b.getName() + "</yellow></hover></click> <gray>— <owner>",
                    Placeholder.unparsed("owner", owner)));
        }
    }

    private void boothInfo(CommandSender s, String[] a) {
        Booth b = a.length >= 2 ? needBooth(s, a, 1)
                : (s instanceof Player p ? plugin.booths().at(p.getLocation()) : null);
        if (b == null) {
            if (a.length < 2) plugin.send(s, "<red>Stand in a booth or give its name.");
            return;
        }
        String owner = b.getOwner() == null ? "vacant" : plugin.nameOf(b.getOwner());
        String members = b.getMembers().isEmpty() ? "none"
                : b.getMembers().stream().map(plugin::nameOf).collect(Collectors.joining(", "));
        s.sendMessage(plugin.parse("""
                <gold><bold><n></bold></gold>
                <gray>Owner:</gray> <white><owner></white>
                <gray>Trusted:</gray> <white><members></white>
                <gray>About:</gray> <white><desc></white>""",
                Placeholder.unparsed("n", b.getName()),
                Placeholder.unparsed("owner", owner),
                Placeholder.unparsed("members", members),
                Placeholder.unparsed("desc", b.getDescription().isEmpty() ? "—" : b.getDescription())));
    }

    private void boothSetSpawn(CommandSender s) {
        Player p = player(s);
        if (p == null) return;
        Booth b = managed(p);
        if (b == null) return;
        if (!b.contains(p.getLocation())) {
            plugin.send(p, "<red>Stand inside the booth to set its teleport point.");
            return;
        }
        b.setSpawn(Spot.of(p.getLocation()));
        plugin.booths().save();
        plugin.send(p, "<green>Teleport point updated.");
    }

    private void boothSetDesc(CommandSender s, String[] a) {
        Player p = player(s);
        if (p == null) return;
        if (a.length < 2) {
            plugin.send(p, "<red>Usage: /fair booth setdesc [text...]");
            return;
        }
        Booth b = managed(p);
        if (b == null) return;
        String text = String.join(" ", Arrays.copyOfRange(a, 1, a.length));
        if (text.length() > 120) text = text.substring(0, 120);
        b.setDescription(text);
        plugin.booths().save();
        plugin.send(p, "<green>Description updated.");
    }

    private void boothTrust(CommandSender s, String[] a, boolean add) {
        Player p = player(s);
        if (p == null) return;
        if (a.length < 2) {
            plugin.send(p, "<red>Usage: /fair booth " + (add ? "trust" : "untrust") + " [player]");
            return;
        }
        Booth b = managed(p);
        if (b == null) return;
        OfflinePlayer target = offline(a[1]);
        if (target == null) {
            plugin.send(p, "<red>I don't know a player called <white><n></white>.", Placeholder.unparsed("n", a[1]));
            return;
        }
        if (add) b.getMembers().add(target.getUniqueId());
        else b.getMembers().remove(target.getUniqueId());
        plugin.booths().save();
        plugin.send(p, "<green><n> " + (add ? "can now build in" : "can no longer build in") + " <white><b></white>.",
                Placeholder.unparsed("n", a[1]), Placeholder.unparsed("b", b.getName()));
    }

    // ---- events ------------------------------------------------------------

    private void event(CommandSender s, String[] a) {
        if (a.length == 0) {
            plugin.send(s, "<gray>Try: <white>add, remove, list, tp");
            return;
        }
        switch (a[0].toLowerCase(Locale.ROOT)) {
            case "add" -> eventAdd(s, a);
            case "remove" -> eventRemove(s, a);
            case "list" -> schedule(s);
            case "tp" -> eventTp(s, a);
            default -> plugin.send(s, "<red>Unknown event command.");
        }
    }

    private void eventAdd(CommandSender s, String[] a) {
        if (!admin(s)) return;
        Player p = player(s);
        if (p == null) return;
        if (a.length < 5) {
            plugin.send(p, "<red>Usage: /fair event add [id] [when] [minutes] [title...]");
            plugin.send(p, "<gray>when = <white>18:30</white> (next occurrence), <white>15m</white> or <white>2h</white> from now. You'll be the event's teleport point.");
            return;
        }
        EventManager em = plugin.events();
        if (!NAME.matcher(a[1]).matches()) {
            plugin.send(p, "<red>Event ids can only use letters, numbers, - and _.");
            return;
        }
        if (em.get(a[1]) != null) {
            plugin.send(p, "<red>An event with that id already exists.");
            return;
        }
        Long start = em.parseStart(a[2]);
        if (start == null) {
            plugin.send(p, "<red>I couldn't read that time. Use <white>18:30</white>, <white>15m</white> or <white>2h</white>.");
            return;
        }
        int minutes;
        try {
            minutes = Integer.parseInt(a[3]);
        } catch (NumberFormatException ex) {
            minutes = -1;
        }
        if (minutes < 1 || minutes > 1440) {
            plugin.send(p, "<red>Duration must be between 1 and 1440 minutes.");
            return;
        }
        String title = String.join(" ", Arrays.copyOfRange(a, 4, a.length));
        FairEvent e = new FairEvent(a[1], title, start, minutes, Spot.of(p.getLocation()));
        em.add(e);
        Bukkit.getServer().sendMessage(plugin.prefixed(
                "<yellow>New event:</yellow> <white><title></white> <gray>at</gray> <white><time></white> <gray>(<mins> min)</gray>",
                Placeholder.unparsed("title", title),
                Placeholder.unparsed("time", em.clock(start)),
                Placeholder.unparsed("mins", String.valueOf(minutes))));
    }

    private void eventRemove(CommandSender s, String[] a) {
        if (!admin(s)) return;
        FairEvent e = a.length >= 2 ? plugin.events().get(a[1]) : null;
        if (e == null) {
            plugin.send(s, "<red>No such event. Usage: /fair event remove [id]");
            return;
        }
        plugin.events().remove(e);
        plugin.send(s, "<green>Event removed.");
    }

    private void eventTp(CommandSender s, String[] a) {
        Player p = player(s);
        if (p == null) return;
        FairEvent e = a.length >= 2 ? plugin.events().get(a[1]) : null;
        if (e == null) {
            plugin.send(p, "<red>No such event.");
            return;
        }
        Location l = e.getSpot() == null ? null : e.getSpot().toLocation();
        if (l == null) {
            plugin.send(p, "<red>This event has no teleport point.");
            return;
        }
        p.teleport(l);
        plugin.send(p, "<green>Teleported to <white><t></white>.", Placeholder.unparsed("t", e.getTitle()));
    }

    private void schedule(CommandSender s) {
        EventManager em = plugin.events();
        List<FairEvent> list = em.sorted();
        if (list.isEmpty()) {
            plugin.send(s, "<gray>No events scheduled right now.");
            return;
        }
        s.sendMessage(plugin.parse("<gold><bold>Convention schedule</bold></gold>"));
        long now = System.currentTimeMillis();
        for (FairEvent e : list) {
            String when = now >= e.startMillis()
                    ? "<red><bold>LIVE</bold></red>"
                    : "<yellow>" + em.clock(e.startMillis()) + "</yellow> <gray>(in " + EventManager.relative(e.startMillis() - now) + ")</gray>";
            s.sendMessage(plugin.parse(when + " <white><title></white> "
                            + "<click:run_command:'/fair event tp " + e.getKey() + "'><hover:show_text:'<gray>Click to teleport'><aqua>[teleport]</aqua></hover></click>",
                    Placeholder.unparsed("title", e.getTitle())));
        }
    }

    // ---- passport ----------------------------------------------------------

    private void passport(CommandSender s) {
        Player p = player(s);
        if (p == null) return;
        PassportManager pm = plugin.passports();
        List<Booth> stamped = pm.validStamps(p.getUniqueId());
        int total = plugin.booths().all().size();
        p.sendMessage(plugin.parse("<gold><bold>Your passport</bold></gold> <gray>— " + stamped.size() + "/" + pm.required()
                + " stamps needed (" + total + " booths at the fair)"));
        if (stamped.isEmpty()) {
            plugin.send(p, "<gray>Walk into booths to collect stamps!");
            return;
        }
        for (Booth b : stamped) {
            p.sendMessage(plugin.parse("<green>✔</green> <click:run_command:'/fair booth tp " + b.getName() + "'><white><n></white></click>",
                    Placeholder.unparsed("n", b.getName())));
        }
    }

    // ---- Craftcoins --------------------------------------------------------

    private long parseAmount(String raw, boolean allowZero) {
        try {
            long v = Long.parseLong(raw);
            if (v < 0 || (v == 0 && !allowZero) || v > 1_000_000_000L) return -1;
            return v;
        } catch (NumberFormatException ex) {
            return -1;
        }
    }

    private void coins(CommandSender s, String[] a) {
        EconomyManager eco = plugin.economy();
        if (a.length == 0 || a[0].equalsIgnoreCase("balance")) {
            Player p = player(s);
            if (p == null) return;
            plugin.send(p, "<gray>You have <gold>" + eco.format(eco.balance(p.getUniqueId())) + "</gold>. Spend them in <white>/fair shop</white>.");
            return;
        }
        switch (a[0].toLowerCase(Locale.ROOT)) {
            case "pay" -> coinsPay(s, a);
            case "top" -> coinsTop(s);
            case "give", "take", "set" -> coinsAdmin(s, a);
            default -> plugin.send(s, "<red>Usage: /coins [pay|top] <gray>(admins: give, take, set)");
        }
    }

    private void coinsPay(CommandSender s, String[] a) {
        Player p = player(s);
        if (p == null) return;
        EconomyManager eco = plugin.economy();
        if (!plugin.getConfig().getBoolean("economy.allow-pay", true)) {
            plugin.send(p, "<red>Paying other players is turned off.");
            return;
        }
        if (a.length < 3) {
            plugin.send(p, "<red>Usage: /coins pay [player] [amount]");
            return;
        }
        Player target = Bukkit.getPlayerExact(a[1]);
        if (target == null) {
            plugin.send(p, "<red>That player needs to be online.");
            return;
        }
        if (target.equals(p)) {
            plugin.send(p, "<red>You can't pay yourself.");
            return;
        }
        long amount = parseAmount(a[2], false);
        if (amount < 0) {
            plugin.send(p, "<red>Please enter a whole number of coins, 1 or more.");
            return;
        }
        if (!eco.take(p.getUniqueId(), amount)) {
            plugin.send(p, "<red>You only have <white>" + eco.format(eco.balance(p.getUniqueId())) + "</white>.");
            return;
        }
        eco.add(target.getUniqueId(), amount);
        plugin.send(p, "<green>You sent <gold>" + eco.format(amount) + "</gold> to <white><n></white>.", Placeholder.unparsed("n", target.getName()));
        plugin.send(target, "<green><n> sent you <gold>" + eco.format(amount) + "</gold>!", Placeholder.unparsed("n", p.getName()));
    }

    private void coinsTop(CommandSender s) {
        List<Map.Entry<UUID, Long>> top = plugin.economy().top(5);
        if (top.isEmpty()) {
            plugin.send(s, "<gray>Nobody has earned any Craftcoins yet.");
            return;
        }
        s.sendMessage(plugin.parse("<gold><bold>Richest visitors</bold></gold>"));
        int rank = 1;
        for (Map.Entry<UUID, Long> e : top) {
            s.sendMessage(plugin.parse("<yellow>#" + rank++ + "</yellow> <white><n></white> <gold>" + plugin.economy().format(e.getValue()) + "</gold>",
                    Placeholder.unparsed("n", plugin.nameOf(e.getKey()))));
        }
    }

    private void coinsAdmin(CommandSender s, String[] a) {
        if (!admin(s)) return;
        if (a.length < 3) {
            plugin.send(s, "<red>Usage: /coins " + a[0].toLowerCase(Locale.ROOT) + " [player] [amount]");
            return;
        }
        OfflinePlayer target = offline(a[1]);
        if (target == null) {
            plugin.send(s, "<red>I don't know a player called <white><n></white>.", Placeholder.unparsed("n", a[1]));
            return;
        }
        String op = a[0].toLowerCase(Locale.ROOT);
        long amount = parseAmount(a[2], op.equals("set"));
        if (amount < 0) {
            plugin.send(s, "<red>Please enter a whole number of coins.");
            return;
        }
        EconomyManager eco = plugin.economy();
        UUID id = target.getUniqueId();
        switch (op) {
            case "give" -> eco.add(id, amount);
            case "take" -> eco.set(id, eco.balance(id) - amount);
            default -> eco.set(id, amount);
        }
        plugin.send(s, "<green><n> now has <gold>" + eco.format(eco.balance(id)) + "</gold>.", Placeholder.unparsed("n", a[1]));
    }

    private List<String> coinsTab(CommandSender s, String[] a) {
        if (a.length == 1) {
            List<String> options = new ArrayList<>(List.of("pay", "top"));
            if (s.hasPermission("minefair.admin")) options.addAll(List.of("give", "take", "set"));
            return filter(options, a[0]);
        }
        if (a.length == 2 && List.of("pay", "give", "take", "set").contains(a[0].toLowerCase(Locale.ROOT))) {
            return onlinePlayers(a[1]);
        }
        return List.of();
    }

    // ---- cosmetics ---------------------------------------------------------

    private void shop(CommandSender s) {
        Player p = player(s);
        if (p == null) return;
        plugin.shop().open(p);
    }

    private void hat(CommandSender s, String[] a) {
        Player p = player(s);
        if (p == null) return;
        CosmeticManager cm = plugin.cosmetics();
        if (a.length == 0) {
            plugin.send(p, "<gray>Your hats: <white><list></white><gray>. Wear one with <white>/fair hat [id]</white>, remove with <white>/fair hat off</white>, or browse <white>/fair shop</white>.",
                    Placeholder.unparsed("list", String.join(", ", cm.ownedHatIds(p.getUniqueId()))));
            return;
        }
        if (a[0].equalsIgnoreCase("off")) {
            cm.unequip(p);
            plugin.send(p, "<green>Hat removed.");
            return;
        }
        CosmeticManager.Hat hat = cm.hat(a[0]);
        if (hat == null) {
            plugin.send(p, "<red>No hat called <white><n></white>.", Placeholder.unparsed("n", a[0]));
            return;
        }
        if (!cm.owns(p.getUniqueId(), hat)) {
            plugin.send(p, "<red>You don't own that hat yet. Buy it in <white>/fair shop</white>.");
            return;
        }
        cm.equipHat(p, hat);
    }

    private void emote(CommandSender s, String[] a) {
        Player p = player(s);
        if (p == null) return;
        CosmeticManager cm = plugin.cosmetics();
        if (a.length == 0) {
            plugin.send(p, "<gray>Your emotes: <white><list></white><gray>. Play one with <white>/fair emote [id]</white>, or browse <white>/fair shop</white>.",
                    Placeholder.unparsed("list", String.join(", ", cm.ownedEmoteIds(p.getUniqueId()))));
            return;
        }
        CosmeticManager.Emote emote = cm.emote(a[0]);
        if (emote == null) {
            plugin.send(p, "<red>No emote called <white><n></white>.", Placeholder.unparsed("n", a[0]));
            return;
        }
        if (!cm.owns(p.getUniqueId(), emote)) {
            plugin.send(p, "<red>You don't own that emote yet. Buy it in <white>/fair shop</white>.");
            return;
        }
        cm.playEmote(p, emote);
    }

    // ---- tab completion ----------------------------------------------------

    @Override
    public List<String> onTabComplete(CommandSender s, Command c, String alias, String[] a) {
        if (c.getName().equalsIgnoreCase("coins")) return coinsTab(s, a);
        if (a.length == 1) {
            return filter(List.of("help", "booth", "event", "schedule", "passport", "coins", "shop", "hat", "emote",
                    "pos1", "pos2", "reload"), a[0]);
        }
        String sub = a[0].toLowerCase(Locale.ROOT);

        if (sub.equals("coins") || sub.equals("balance")) return coinsTab(s, Arrays.copyOfRange(a, 1, a.length));
        if (s instanceof Player pl && a.length == 2) {
            if (sub.equals("hat")) {
                List<String> ids = new ArrayList<>(plugin.cosmetics().ownedHatIds(pl.getUniqueId()));
                ids.add("off");
                return filter(ids, a[1]);
            }
            if (sub.equals("emote")) return filter(plugin.cosmetics().ownedEmoteIds(pl.getUniqueId()), a[1]);
        }

        if (sub.equals("booth") || sub.equals("b")) {
            if (a.length == 2) {
                return filter(List.of("create", "delete", "assign", "claim", "release", "tp", "list", "info",
                        "setspawn", "setdesc", "trust", "untrust"), a[1]);
            }
            String op = a[1].toLowerCase(Locale.ROOT);
            if (a.length == 3) {
                if (List.of("delete", "assign", "claim", "release", "tp", "info").contains(op)) {
                    return filter(plugin.booths().all().stream().map(Booth::getName).toList(), a[2]);
                }
                if (op.equals("trust") || op.equals("untrust")) return onlinePlayers(a[2]);
            }
            if (a.length == 4 && op.equals("assign")) return onlinePlayers(a[3]);
        }

        if (sub.equals("event") || sub.equals("e")) {
            if (a.length == 2) return filter(List.of("add", "remove", "list", "tp"), a[1]);
            String op = a[1].toLowerCase(Locale.ROOT);
            if (a.length == 3 && (op.equals("remove") || op.equals("tp"))) {
                return filter(plugin.events().sorted().stream().map(FairEvent::getId).toList(), a[2]);
            }
            if (a.length == 4 && op.equals("add")) return filter(List.of("15m", "30m", "1h", "18:00"), a[3]);
        }
        return List.of();
    }

    private List<String> onlinePlayers(String prefix) {
        return filter(Bukkit.getOnlinePlayers().stream().map(Player::getName).toList(), prefix);
    }

    private static List<String> filter(Collection<String> options, String prefix) {
        String p = prefix.toLowerCase(Locale.ROOT);
        return options.stream().filter(o -> o.toLowerCase(Locale.ROOT).startsWith(p)).sorted().toList();
    }
}
