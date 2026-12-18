package dev.minefair;

import org.bukkit.Location;
import org.bukkit.World;

import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

public final class Booth {

    private final String name;
    private final String world;
    private final int minX, minY, minZ, maxX, maxY, maxZ;

    private UUID owner;
    private final Set<UUID> members = new LinkedHashSet<>();
    private String description = "";
    private Spot spawn;

    public Booth(String name, String world, int x1, int y1, int z1, int x2, int y2, int z2) {
        this.name = name;
        this.world = world;
        this.minX = Math.min(x1, x2);
        this.minY = Math.min(y1, y2);
        this.minZ = Math.min(z1, z2);
        this.maxX = Math.max(x1, x2);
        this.maxY = Math.max(y1, y2);
        this.maxZ = Math.max(z1, z2);
    }

    public String getName() { return name; }
    public String getKey() { return name.toLowerCase(Locale.ROOT); }
    public String getWorld() { return world; }
    public int[] getMin() { return new int[]{minX, minY, minZ}; }
    public int[] getMax() { return new int[]{maxX, maxY, maxZ}; }

    public UUID getOwner() { return owner; }
    public void setOwner(UUID owner) { this.owner = owner; }
    public Set<UUID> getMembers() { return members; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description == null ? "" : description; }
    public Spot getSpawn() { return spawn; }
    public void setSpawn(Spot spawn) { this.spawn = spawn; }

    public boolean contains(Location l) {
        World w = l.getWorld();
        return w != null && w.getName().equals(world)
                && l.getBlockX() >= minX && l.getBlockX() <= maxX
                && l.getBlockY() >= minY && l.getBlockY() <= maxY
                && l.getBlockZ() >= minZ && l.getBlockZ() <= maxZ;
    }

    public boolean canBuild(UUID id) {
        return id.equals(owner) || members.contains(id);
    }

    public boolean overlaps(Booth o) {
        return world.equals(o.world)
                && minX <= o.maxX && maxX >= o.minX
                && minY <= o.maxY && maxY >= o.minY
                && minZ <= o.maxZ && maxZ >= o.minZ;
    }
}
