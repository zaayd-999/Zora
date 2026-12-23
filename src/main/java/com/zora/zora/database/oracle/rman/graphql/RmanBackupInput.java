package com.zora.zora.database.oracle.rman.graphql;
import com.zora.zora.database.oracle.rman.dto.BackupRequest;
import com.zora.zora.database.oracle.rman.enums.BackupType;
import java.util.List;
public record RmanBackupInput(BackupType type, List<String> objects, String tag,
                              boolean compressed, boolean plusArchivelog) {
    public BackupRequest toRequest() {
        return new BackupRequest(type, objects, tag, compressed, plusArchivelog);
    }
}
