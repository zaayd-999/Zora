package com.zora.zora.ssh;

import net.schmizz.sshj.SSHClient;

import java.io.IOException;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.EnumSet;
import java.util.HexFormat;
import net.schmizz.sshj.sftp.OpenMode;

public final class SSHService implements AutoCloseable {

    private static final int CONNECT_TIMEOUT_MS = 10_000;
    private static final int AUTH_TIMEOUT_MS = 15_000;

    private final SSHClient client;

    private SSHService(SSHClient client) {
        this.client = client;
    }

    public static SSHService connect(String host, int port, String username, String privateKey, Path knownHosts)
            throws IOException {
        return connect(host, port, username, privateKey, client -> client.loadKnownHosts(knownHosts.toFile()));
    }

    public static SSHService connect(String host, int port, String username, String privateKey, String hostFingerprint)
            throws IOException {
        return connect(host, port, username, privateKey, client -> client.addHostKeyVerifier(hostFingerprint));
    }

    private static SSHService connect(String host, int port, String username, String privateKey,
                                      HostVerification verification) throws IOException {
        SSHClient client = new SSHClient();
        try {
            client.setConnectTimeout(CONNECT_TIMEOUT_MS);
            client.setTimeout(AUTH_TIMEOUT_MS);
            verification.configure(client);
            var key = client.loadKeys(privateKey, null, null);
            client.connect(host, port);
            client.authPublickey(username, key);
            client.setTimeout(0);
            return new SSHService(client);
        } catch (IOException | RuntimeException failure) {
            try {
                client.close();
            } catch (IOException closeFailure) {
                failure.addSuppressed(closeFailure);
            }
            throw failure;
        }
    }

    @FunctionalInterface
    private interface HostVerification {
        void configure(SSHClient client) throws IOException;
    }

    public boolean isConnected() {
        return client.isConnected() && client.isAuthenticated();
    }

    /** Copy a new file exclusively, stream without storing it locally, then reread the target to verify SHA-256. */
    public String copyVerifiedTo(SSHService destination, String sourcePath, String destinationPath) throws IOException {
        client.setTimeout(30_000);
        destination.client.setTimeout(30_000);
        try (var from = client.newSFTPClient(); var to = destination.client.newSFTPClient()) {
            long size = from.size(sourcePath);
            MessageDigest sourceDigest = sha256(), destinationDigest = sha256();
            byte[] buffer = new byte[32 * 1024];
            long offset = 0;
            try (var reader = from.open(sourcePath, EnumSet.of(OpenMode.READ));
                 var writer = to.open(destinationPath, EnumSet.of(OpenMode.WRITE, OpenMode.CREAT, OpenMode.EXCL))) {
                int count;
                while ((count = reader.read(offset, buffer, 0, buffer.length)) > 0) {
                    writer.write(offset, buffer, 0, count); sourceDigest.update(buffer, 0, count); offset += count;
                }
            }
            if (offset != size || from.size(sourcePath) != size || to.size(destinationPath) != size) throw new IOException("File size changed or the copy was incomplete. Treat destination as unverified.");
            long checked = 0;
            try (var reader = to.open(destinationPath, EnumSet.of(OpenMode.READ))) {
                int count;
                while ((count = reader.read(checked, buffer, 0, buffer.length)) > 0) { destinationDigest.update(buffer, 0, count); checked += count; }
            }
            byte[] digest = sourceDigest.digest();
            if (checked != size || !MessageDigest.isEqual(digest, destinationDigest.digest())) throw new IOException("Destination checksum mismatch; do not import this copy.");
            return HexFormat.of().formatHex(digest);
        }
    }

    private static MessageDigest sha256() {
        try { return MessageDigest.getInstance("SHA-256"); }
        catch (NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
    }

    @Override
    public void close() throws IOException {
        client.close();
    }
}
