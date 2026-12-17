package com.zora.zora.service;

import com.zora.zora.repository.ServerRegistrationRepository;
import com.zora.zora.ssh.SSHService;
import org.springframework.stereotype.Service;
import java.sql.SQLException;
import java.util.UUID;
import java.util.concurrent.*;

@Service
public class MigrationTransferService {
    private final OracleMigrationService migration;
    private final ServerRegistrationRepository registrations;
    private final ConcurrentMap<String, Transfer> jobs = new ConcurrentHashMap<>();
    private final ThreadPoolExecutor worker = new ThreadPoolExecutor(1,1,0,TimeUnit.SECONDS,new ArrayBlockingQueue<>(3), r -> { Thread t = new Thread(r,"migration-file-copy"); t.setDaemon(true); return t; });
    public MigrationTransferService(OracleMigrationService migration, ServerRegistrationRepository registrations) { this.migration=migration;this.registrations=registrations; }
    public record Input(String sourceServerId,String targetServerId,String sourceDirectory,String sourceFile,String targetDirectory,String sourceContainer,String targetContainer) {}
    public record Transfer(String id,String state,String sourcePath,String targetPath,String checksum,String message) {}

    public Transfer start(UUID owner, Input input, boolean confirmed) throws SQLException {
        if (!confirmed) throw new IllegalArgumentException("Confirm export has completed and files are stable before copying.");
        
        var source = migration.inventory(owner,input.sourceServerId(),input.sourceContainer()); var target = migration.inventory(owner,input.targetServerId(),input.targetContainer());
        String sourcePath;
        if (OracleMigrationService.absolutePath(input.sourceFile())) {
            sourcePath = source.datafiles().stream().filter(f -> f.path().equals(input.sourceFile()) && "READ ONLY".equals(f.status())).findFirst()
                    .orElseThrow(() -> new IllegalArgumentException("Physical source file must match a read-only user tablespace in the manifest.")).path();
        } else {
            if (input.sourceFile() == null || !input.sourceFile().matches("[A-Za-z0-9_-]+\\.dmp")) throw new IllegalArgumentException("Enter an actual .dmp filename or a read-only datafile path from the manifest.");
            sourcePath = join(directoryPath(source,input.sourceDirectory()),input.sourceFile());
        }
        String fileName = sourcePath.substring(Math.max(sourcePath.lastIndexOf('/'),sourcePath.lastIndexOf('\\'))+1);
        String targetPath = join(directoryPath(target,input.targetDirectory()), fileName);
        if (input.sourceServerId().equals(input.targetServerId()) && sourcePath.equals(targetPath)) throw new IllegalArgumentException("Both paths refer to the same file. Use the existing shared file or choose another destination directory.");
        if (!OracleMigrationService.absolutePath(sourcePath) || !OracleMigrationService.absolutePath(targetPath)) throw new IllegalArgumentException("Both Oracle host file paths must be absolute.");
        // Validate both SSH registrations before a job is queued; credentials remain server-side.
        registrations.resolveSsh(owner,UUID.fromString(input.sourceServerId()));
        registrations.resolveSsh(owner,UUID.fromString(input.targetServerId()));
        String id=UUID.randomUUID().toString(), key=owner+"/"+id;
        if(jobs.size()>500) jobs.entrySet().removeIf(e -> !e.getValue().state().equals("QUEUED") && !e.getValue().state().equals("COPYING"));
        Transfer status=new Transfer(id,"QUEUED",sourcePath,targetPath,null,"Waiting for file transfer.");jobs.put(key,status);
        try { worker.execute(()-> {
            jobs.put(key,new Transfer(id,"COPYING",sourcePath,targetPath,null,"Copying, then verifying destination checksum."));
            try {
                var a=registrations.resolveSsh(owner, UUID.fromString(input.sourceServerId())); var b=registrations.resolveSsh(owner, UUID.fromString(input.targetServerId()));
                try(var from=SSHService.connect(a.host(),a.port(),a.username(),a.privateKey(),a.hostFingerprint()); var to=SSHService.connect(b.host(),b.port(),b.username(),b.privateKey(),b.hostFingerprint())) {
                    String digest=from.copyVerifiedTo(to,sourcePath,targetPath);
                    jobs.put(key,new Transfer(id,"VERIFIED",sourcePath,targetPath,digest,"Copy completed and SHA-256 verified."));
                }
            } catch(Exception failure) { jobs.put(key,new Transfer(id,"FAILED",sourcePath,targetPath,null,"Copy or verification failed. Destination may contain a partial file; never import it. Check SSH permissions, network and whether the destination already exists.")); }
        }); } catch(RejectedExecutionException e) { jobs.remove(key);throw new IllegalArgumentException("Transfer queue is full. Try again after existing transfers finish."); }
        return status;
    }
    public Transfer status(UUID owner,String id) { var job=jobs.get(owner+"/"+id); if(job==null)throw new IllegalArgumentException("Transfer not found."); return job; }
    private String directoryPath(OracleMigrationService.Inventory inventory,String directory) {return inventory.directories().stream().filter(d -> d.directoryName().equals(directory)).findFirst().orElseThrow(()->new IllegalArgumentException("Oracle directory not found.")).directoryPath();}
    private String join(String path,String file) { return path.endsWith("/")||path.endsWith("\\")?path+file:path+(path.contains("\\")?"\\":"/")+file; }
}
