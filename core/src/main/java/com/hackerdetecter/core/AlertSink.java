package com.hackerdetecter.core;

/** Where alerts go (usually the local chat). Implemented by each platform adapter. */
public interface AlertSink {
    /**
     * @param playerName the suspected player
     * @param checkName  human readable check name, e.g. "Reach"
     * @param detail     short evidence string, e.g. "3.87 blocks"
     * @param vl         current violation level for this player/check
     * @param belowThreshold true for a debug-mode flag that would not have alerted normally
     */
    void alert(String playerName, String checkName, String detail, double vl, boolean belowThreshold);
}
