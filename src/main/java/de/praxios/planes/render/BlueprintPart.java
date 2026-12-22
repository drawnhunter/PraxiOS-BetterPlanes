package de.praxios.planes.render;

import org.joml.Vector3f;

public record BlueprintPart(String id, PartRole role, Vector3f offset, Vector3f scale, Vector3f eulerDeg) {
    public BlueprintPart {
        offset = new Vector3f(offset);
        scale = new Vector3f(scale);
        eulerDeg = new Vector3f(eulerDeg);
    }

    @Override public Vector3f offset() { return new Vector3f(offset); }
    @Override public Vector3f scale() { return new Vector3f(scale); }
    @Override public Vector3f eulerDeg() { return new Vector3f(eulerDeg); }
}
