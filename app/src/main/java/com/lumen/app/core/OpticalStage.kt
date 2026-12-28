package com.lumen.app.core

/**
 * Scientifically accurate classification for every logged experiment record.
 * Prevents conflating screen display or diffuse LED illumination with wall projection.
 */
enum class OpticalStage(val label: String) {
    DIAGNOSTIC_BASELINE("Diagnostic Baseline"),
    DIFFUSE_ILLUMINATION("Diffuse Illumination"),
    CAMERA_CAPTURE("Camera Capture"),
    VIDEO_RECEIVED("Video Received"),
    VIDEO_DISPLAYED("Video Displayed"),
    OPTICAL_IMAGE("Optical Image"),
    WALL_PROJECTION("Wall Projection")
}
