package fr.pvpfaction.model;

public record AdminRegion(
	int id,
	ZoneType zoneType,
	String dimension,
	int minX,
	int minY,
	int minZ,
	int maxX,
	int maxY,
	int maxZ
) {
	public boolean contains(String dim, int x, int y, int z) {
		return dimension.equals(dim)
			&& x >= minX && x <= maxX
			&& y >= minY && y <= maxY
			&& z >= minZ && z <= maxZ;
	}

	public boolean intersectsChunk(String dim, int chunkX, int chunkZ) {
		if (!dimension.equals(dim)) {
			return false;
		}
		int cMinX = chunkX << 4;
		int cMaxX = cMinX + 15;
		int cMinZ = chunkZ << 4;
		int cMaxZ = cMinZ + 15;
		return cMaxX >= minX && cMinX <= maxX && cMaxZ >= minZ && cMinZ <= maxZ;
	}
}
