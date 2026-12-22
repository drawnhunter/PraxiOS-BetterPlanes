package de.praxios.planes.model;

public enum AudioMode {
    AUTO,
    RESOURCE_PACK,
    VANILLA,
    MUTED;

    public AudioMode next() {
        return values()[(ordinal() + 1) % values().length];
    }
}
