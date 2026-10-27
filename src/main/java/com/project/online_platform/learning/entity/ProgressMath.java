package com.project.online_platform.learning.entity;

/** Pure progress rules, no Spring: BR-LRN-01 and BR-LRN-02. */
public final class ProgressMath {

    private ProgressMath() {
    }

    /** BR-LRN-01: completed / total as a whole number rounded down; 0 for a course with no lesson. */
    public static int percent(int completed, int total) {
        if (total <= 0 || completed <= 0) {
            return 0;
        }
        if (completed >= total) {
            return 100;
        }
        return (int) ((long) completed * 100 / total);
    }

    /** Seconds needed to reach {@code thresholdPercent} of a video (rounded up). */
    public static int requiredSeconds(int durationSeconds, int thresholdPercent) {
        return (int) Math.ceil(durationSeconds * thresholdPercent / 100.0);
    }

    /** BR-LRN-02 for videos. An unknown duration has no threshold. */
    public static boolean videoWatched(Integer furthestSeconds, Integer durationSeconds, int thresholdPercent) {
        if (durationSeconds == null || durationSeconds <= 0) {
            return true;
        }
        return furthestSeconds != null && furthestSeconds >= requiredSeconds(durationSeconds, thresholdPercent);
    }

    /** BR-LRN-02 for documents: read to {@code thresholdPercent} of the pages. */
    public static boolean documentRead(Integer furthestPercent, int thresholdPercent) {
        return furthestPercent != null && furthestPercent >= thresholdPercent;
    }
}
