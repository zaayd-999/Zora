package com.zora.zora.database.oracle.rman.validation;

import com.zora.zora.database.oracle.rman.dto.BackupRequest;
import com.zora.zora.database.oracle.rman.enums.BackupType;
import java.util.Objects;
public final class RmanValidator {
 private RmanValidator() {}
 public static String identifier(String value) {
  if (value == null || !value.matches("[A-Za-z][A-Za-z0-9_$#]{0,127}")) throw new IllegalArgumentException("Invalid Oracle identifier");
  return value.toUpperCase(java.util.Locale.ROOT);
 }
 public static String datafile(String value) {
  if (value == null || !value.matches("[1-9][0-9]{0,8}")) throw new IllegalArgumentException("Expected positive datafile number");
  return value;
 }
 public static String tag(String value) {
  if (value == null || !value.matches("[A-Za-z0-9_]{1,30}")) throw new IllegalArgumentException("Invalid RMAN tag");
  return value;
 }
 public static void validate(BackupRequest r) {
  Objects.requireNonNull(r);
  boolean selection = r.type()==BackupType.TABLESPACE || r.type()==BackupType.DATAFILE;
  if (selection != !r.objects().isEmpty()) throw new IllegalArgumentException("Invalid object selection");
  if (r.type()==BackupType.TABLESPACE) r.objects().forEach(RmanValidator::identifier);
  if (r.type()==BackupType.DATAFILE) r.objects().forEach(RmanValidator::datafile);
  if (r.tag()!=null) tag(r.tag());
  if (r.plusArchivelog() && switch(r.type()) { case FULL, LEVEL_0, LEVEL_1_DIFFERENTIAL, LEVEL_1_CUMULATIVE -> false; default -> true; }) throw new IllegalArgumentException("PLUS ARCHIVELOG requires database backup");
 }
}
