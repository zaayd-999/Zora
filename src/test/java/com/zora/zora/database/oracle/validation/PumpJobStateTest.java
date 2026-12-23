package com.zora.zora.database.oracle.validation;

import com.zora.zora.database.oracle.datapump.enums.PumpJobState;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class PumpJobStateTest {

    @Test
    void shouldConvertAllKnownStates() {

        for (PumpJobState state : PumpJobState.values()) {

            if (state == PumpJobState.UNKNOWN) {
                continue;
            }

            assertEquals(
                    state,
                    PumpJobState.fromOracle(
                            state.name().replace('_', ' ')
                    )
            );
        }
    }

    @Test
    void shouldConvertNotRunning() {
        assertEquals(
                PumpJobState.NOT_RUNNING,
                PumpJobState.fromOracle("NOT RUNNING")
        );
    }

    @Test
    void shouldHandleLowercase() {
        assertEquals(
                PumpJobState.EXECUTING,
                PumpJobState.fromOracle("executing")
        );
    }

    @Test
    void shouldHandleWhitespace() {
        assertEquals(
                PumpJobState.EXECUTING,
                PumpJobState.fromOracle("  EXECUTING  ")
        );
    }

    @Test
    void shouldHandleUnknownState() {
        assertEquals(
                PumpJobState.UNKNOWN,
                PumpJobState.fromOracle("INVALID_STATE")
        );
    }

    @Test
    void shouldHandleNullState() {
        assertEquals(
                PumpJobState.UNKNOWN,
                PumpJobState.fromOracle(null)
        );
    }

    @Test
    void shouldHandleEmptyState() {
        assertEquals(
                PumpJobState.UNKNOWN,
                PumpJobState.fromOracle("")
        );
    }

    @Test
    void shouldHandleBlankState() {
        assertEquals(
                PumpJobState.UNKNOWN,
                PumpJobState.fromOracle("   ")
        );
    }
}