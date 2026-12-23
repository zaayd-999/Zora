package com.zora.zora.infrastructure.ssh.verification;

public class SSHHostKeyDiscoveryDemo {

    public static void main(String[] args) throws Exception {

        SSHHostKeyDiscovery discovery =
                new SSHHostKeyDiscovery();

        String host = "192.168.11.144";
        int port = 22;

        System.out.println("=================================");
        System.out.println("ZORA SSH HOST KEY DISCOVERY");
        System.out.println("=================================");

        System.out.println("Host: " + host);
        System.out.println("Port: " + port);

        SSHHostKeyVerificationResult result =
                discovery.discover(host, port);

        System.out.println("Status: " + result.status());
        System.out.println("Expected: " + result.expectedFingerprint());
        System.out.println("Actual: " + result.actualFingerprint());
        System.out.println("Trusted: " + result.isTrusted());

        System.out.println("=================================");
    }
}