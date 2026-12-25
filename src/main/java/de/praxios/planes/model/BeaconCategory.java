package de.praxios.planes.model;

public enum BeaconCategory {
    RUNWAY,
    SEAPLANE_DOCK,
    HELIPAD,
    CARGO_HUB;

    public BeaconCategory next() { return values()[(ordinal() + 1) % values().length]; }
}
