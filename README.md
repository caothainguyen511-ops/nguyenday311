# VISION X

VISION X is an Android object-detection MVP built with Kotlin, CameraX and on-device Google ML Kit.

## Build
GitHub Actions builds a debug APK on every push to `main`. Download it from the workflow run's **Artifacts** section.

## Features
- Live CameraX preview
- On-device multi-object detection in stream mode
- Detection labels, confidence (when provided by ML Kit), and bounding boxes
- Camera FPS and detected-object count

## Performance
The camera preview FPS and AI inference FPS are different measurements. The initial analyzer uses 640x480 frames and keeps only the latest frame. The actual inference rate depends on the device, lighting and thermal state. Do not interpret the camera FPS counter as AI detection FPS.

## Open locally
Open the repository in Android Studio, sync Gradle, then run the app on a device with a camera. Grant camera permission when prompted.
