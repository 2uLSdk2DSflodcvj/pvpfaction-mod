package fr.pvpfaction.model;

public record LocationData(
	String dimension,
	double x,
	double y,
	double z,
	float yaw,
	float pitch
) {
}
