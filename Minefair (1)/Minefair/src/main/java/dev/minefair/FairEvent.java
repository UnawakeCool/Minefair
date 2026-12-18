package dev.minefair;

import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

public final class FairEvent {

    private final String id;
    private final String title;
    private final long startMillis;
    private final int durationMinutes;
    private final Spot spot; // may be null

    // runtime state (not saved)
    private boolean started;
    private final Set<Integer> reminded = new HashSet<>();

    public FairEvent(String id, String title, long startMillis, int durationMinutes, Spot spot) {
        this.id = id;
        this.title = title;
        this.startMillis = startMillis;
        this.durationMinutes = durationMinutes;
        this.spot = spot;
    }

    public String getId() { return id; }
    public String getKey() { return id.toLowerCase(Locale.ROOT); }
    public String getTitle() { return title; }
    public long startMillis() { return startMillis; }
    public int getDurationMinutes() { return durationMinutes; }
    public long endMillis() { return startMillis + durationMinutes * 60_000L; }
    public Spot getSpot() { return spot; }

    public boolean isStarted() { return started; }
    public void setStarted(boolean started) { this.started = started; }
    public Set<Integer> getReminded() { return reminded; }
}
