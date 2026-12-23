package com.zora.zora.database.oracle.rman.dto;

import java.time.Duration;
import java.util.List;
public record RmanResult(String stdout, String stderr, Integer exitCode, Duration duration, boolean timedOut, boolean truncated, List<String> errors) {
 public RmanResult { errors = List.copyOf(errors); }
 public boolean isSuccessful() { return !timedOut && !truncated && Integer.valueOf(0).equals(exitCode) && errors.isEmpty(); }
}
