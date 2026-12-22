package de.praxios.planes.model;

public enum NametagMode {
    ALWAYS_VISIBLE,
    HOVER_ONLY,
    INFO_TAG;

    public NametagMode next() {
        return values()[(ordinal() + 1) % values().length];
    }
}
