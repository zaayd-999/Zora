package com.zora.zora.dto;

/** The private key is accepted only on writes and is never returned by GraphQL. */
public record SshInput(String host, Integer port, String username, String hostFingerprint, String privateKey) {}
