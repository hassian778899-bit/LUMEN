package com.lumen.app.experiments

/**
 * Pure JVM optical feasibility calculations (unit-testable without an Android device).
 */
object FeasibilityModel {
    fun calculateInverseSquareLux(candela: Double, distanceMeters: Double): Double {
        if (distanceMeters <= 0.0 || candela <= 0.0) return 0.0
        return candela / (distanceMeters * distanceMeters)
    }

    fun estimateUnfocusedDisplayLux(
        luminanceNits: Double,
        widthMeters: Double,
        heightMeters: Double,
        distanceMeters: Double
    ): Double {
        if (luminanceNits <= 0.0 || widthMeters <= 0.0 || heightMeters <= 0.0 || distanceMeters <= 0.0) {
            return 0.0
        }
        return (luminanceNits * widthMeters * heightMeters) / (distanceMeters * distanceMeters)
    }
}
