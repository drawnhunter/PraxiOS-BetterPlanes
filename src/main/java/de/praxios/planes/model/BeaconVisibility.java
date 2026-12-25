package de.praxios.planes.model;

public enum BeaconVisibility {
    PRIVATE,
    SHARED,
    PUBLIC;

    public BeaconVisibility next() { return values()[(ordinal() + 1) % values().length]; }
}
