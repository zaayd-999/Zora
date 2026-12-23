package com.zora.zora.database.oracle.rman.dto;

import com.zora.zora.database.oracle.rman.enums.BackupType;
import java.util.List;
import java.util.Objects;
public record BackupRequest(BackupType type, List<String> objects, String tag, boolean compressed, boolean plusArchivelog) {
 public BackupRequest { Objects.requireNonNull(type); objects = objects == null ? List.of() : List.copyOf(objects); }
}
