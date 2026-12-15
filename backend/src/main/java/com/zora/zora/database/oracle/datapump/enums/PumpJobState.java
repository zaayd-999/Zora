package com.zora.zora.database.oracle.datapump.enums;

import java.util.Locale;

public enum PumpJobState {

    UNDEFINED,
    DEFINING,
    EXECUTING,
    COMPLETING,
    COMPLETED,
    STOPPING,
    STOPPED,
    IDLING,
    NOT_RUNNING,
    UNKNOWN;

    public static PumpJobState fromOracle(String state) {

        if (state == null || state.isBlank()) {
            return UNKNOWN;
        }

        String normalized = state.trim()
                .toUpperCase(Locale.ROOT)
                .replace(' ', '_');

        try {
            return PumpJobState.valueOf(normalized);
        } catch (IllegalArgumentException e) {
            return UNKNOWN;
        }
    }
}
