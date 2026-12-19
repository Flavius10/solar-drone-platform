package com.solar.backend.model.dto;

public record VideoPrepOptions(Double startSeconds, Double endSeconds,
                               Double cropX, Double cropY, Double cropW, Double cropH) {

    public boolean hasTrim() {
        return startSeconds != null || endSeconds != null;
    }

    public boolean hasCrop() {
        return cropX != null && cropY != null && cropW != null && cropH != null;
    }

    public boolean isEmpty() {
        return !hasTrim() && !hasCrop();
    }

    public void validate() {
        if (startSeconds != null && startSeconds < 0) {
            throw new IllegalArgumentException("Start time must be 0 or more.");
        }
        if (endSeconds != null && endSeconds <= 0) {
            throw new IllegalArgumentException("End time must be greater than 0.");
        }
        if (startSeconds != null && endSeconds != null && endSeconds <= startSeconds) {
            throw new IllegalArgumentException("End time must be after the start time.");
        }
        boolean anyCrop = cropX != null || cropY != null || cropW != null || cropH != null;
        if (anyCrop && !hasCrop()) {
            throw new IllegalArgumentException("Crop needs x, y, width and height.");
        }
        if (hasCrop()) {
            if (cropX < 0 || cropY < 0 || cropW < 0.05 || cropH < 0.05 || cropX + cropW > 1.0001 || cropY + cropH > 1.0001) {
                throw new IllegalArgumentException("Crop area is outside the video or too small.");
            }
        }
    }
}
