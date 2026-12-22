package de.praxios.planes.model;

public record PlaneAuditEntry(long timestamp, String actorName, String action) {
}
