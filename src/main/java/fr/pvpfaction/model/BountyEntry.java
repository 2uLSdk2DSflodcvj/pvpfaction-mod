package fr.pvpfaction.model;

import java.util.UUID;

public record BountyEntry(UUID targetUuid, String targetName, double totalAmount, long updatedAtEpochMs) {
}
