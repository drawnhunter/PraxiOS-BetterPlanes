package de.praxios.planes.core.trust;

public enum AccessMode {
    PRIVATE,
    FRIENDS,
    CLAN_VILLAGE,
    PUBLIC;

    public AccessMode next() {
        return values()[(ordinal() + 1) % values().length];
    }
}
