package com.zora.zora.database.oracle.rman.command;

import com.zora.zora.database.oracle.rman.dto.BackupRequest;
import com.zora.zora.database.oracle.rman.validation.RmanValidator;
import java.util.stream.Collectors;
public final class RmanCommandBuilder {
 private RmanCommandBuilder() {}
 public static String backup(BackupRequest r) {
  RmanValidator.validate(r);
  String target = switch(r.type()) {
   case FULL -> "DATABASE";
   case LEVEL_0 -> "INCREMENTAL LEVEL 0 DATABASE";
   case LEVEL_1_DIFFERENTIAL -> "INCREMENTAL LEVEL 1 DATABASE";
   case LEVEL_1_CUMULATIVE -> "INCREMENTAL LEVEL 1 CUMULATIVE DATABASE";
   case TABLESPACE -> "TABLESPACE " + r.objects().stream().map(RmanValidator::identifier).map(x -> "'"+x+"'").collect(Collectors.joining(", "));
   case DATAFILE -> "DATAFILE " + r.objects().stream().map(RmanValidator::datafile).collect(Collectors.joining(", "));
   case CONTROLFILE -> "CURRENT CONTROLFILE";
   case SPFILE -> "SPFILE";
   case ARCHIVELOG -> "ARCHIVELOG ALL";
  };
  return "BACKUP " + (r.compressed()?"AS COMPRESSED BACKUPSET ":"") + target + (r.tag()==null?"":" TAG '"+RmanValidator.tag(r.tag())+"'") + (r.plusArchivelog()?" PLUS ARCHIVELOG":"") + ";";
 }
}
