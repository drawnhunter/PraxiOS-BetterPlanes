package de.praxios.planes.model;

public enum PlaneClass {
    GYROCOPTER("Gyrocopter", 6),
    SCOUT_BIPLANE("Scout Biplane", 9),
    FLOATPLANE("Floatplane", 18),
    CARGO_TWIN("Cargo Twin", 36);

    private final String englishName;
    private final int defaultCargoSlots;

    PlaneClass(String englishName, int defaultCargoSlots) {
        this.englishName = englishName;
        this.defaultCargoSlots = defaultCargoSlots;
    }

    public String englishName() {
        return englishName;
    }

    public int defaultCargoSlots() {
        return defaultCargoSlots;
    }

    public int inventorySize() {
        return this == GYROCOPTER ? 9 : defaultCargoSlots;
    }
}
