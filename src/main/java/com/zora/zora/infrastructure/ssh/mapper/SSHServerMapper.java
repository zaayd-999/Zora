package com.zora.zora.infrastructure.ssh.mapper;

import org.springframework.stereotype.Component;

import com.zora.zora.common.mapping.Mapper;
import com.zora.zora.infrastructure.ssh.dto.SSHServerResponse;
import com.zora.zora.infrastructure.ssh.model.SSHServer;

@Component
public class SSHServerMapper
        implements Mapper<SSHServer, SSHServerResponse> {

    @Override
    public SSHServerResponse toResponse(SSHServer server) {
        return SSHServerResponse.builder()
            .id(server.id())
            .name(server.name())
            .host(server.host())
            .port(server.port())
            .sshUsername(server.sshUsername())
            .publicKey(server.publicKey())
            .keyAlgorithm(server.keyAlgorithm())
            .status(server.status())
            .hostKeyFingerprint(server.hostKeyFingerprint())
            .createdAt(server.createdAt())
            .updatedAt(server.updatedAt())
            .verifiedAt(server.verifiedAt())
            .lastConnectedAt(server.lastConnectedAt())
            .build();
    }
}