package de.praxios.planes.core.trust;

import java.util.EnumSet;
import java.util.Objects;
import java.util.UUID;

public final class TrustEntry {
    private final UUID trustedUuid;
    private final String trustedName;
    private final EnumSet<TrustPermission> permissions;

    public TrustEntry(UUID trustedUuid, String trustedName, EnumSet<TrustPermission> permissions) {
        this.trustedUuid = Objects.requireNonNull(trustedUuid);
        this.trustedName = Objects.requireNonNull(trustedName);
        this.permissions = permissions.isEmpty() ? EnumSet.noneOf(TrustPermission.class) : EnumSet.copyOf(permissions);
    }

    public UUID trustedUuid() { return trustedUuid; }
    public String trustedName() { return trustedName; }
    public EnumSet<TrustPermission> permissions() { return EnumSet.copyOf(permissions); }
    public boolean has(TrustPermission permission) { return permissions.contains(permission); }
    public void toggle(TrustPermission permission) {
        if (!permissions.add(permission)) permissions.remove(permission);
    }
}
