package com.zora.zora.model.authsystem;

import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Column;
import org.springframework.data.relational.core.mapping.Table;

import com.zora.zora.dto.input.authsystem.VerificationCodeType;

import java.time.Instant;
import java.util.UUID;

@Table("user_verification_codes")
public class UserVerificationCodes {

    @Id
    private UUID id;

    @Column("user_id")
    private UUID userId;

    @Column("code_hash")
    private String codeHash;

    @Column("expires_at")
    private Instant expiresAt;

    @Column("used_at")
    private Instant usedAt;

    @Column("issued_at")
    private Instant issuedAt;

    @Column("verified_at")
    private Instant verifiedAt;

    @Column("type")
    private VerificationCodeType type;

    public UserVerificationCodes() {}

    public UUID getId() {
        return id;
    }

    public void setId(UUID id) {
        this.id = id;
    }

    public UUID getUserId() {
        return userId;
    }

    public void setUserId(UUID userId) {
        this.userId = userId;
    }

    public String getCodeHash() {
        return codeHash;
    }

    public void setCodeHash(String codeHash) {
        this.codeHash = codeHash;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public void setExpiresAt(Instant expiresAt) {
        this.expiresAt = expiresAt;
    }

    public Instant getUsedAt() {
        return usedAt;
    }

    public void setUsedAt(Instant usedAt) {
        this.usedAt = usedAt;
    }

    public Instant getIssuedAt() {
        return issuedAt;
    }

    public void setIssuedAt(Instant issuedAt) {
        this.issuedAt = issuedAt;
    }

    public Instant getVerifiedAt() {
        return verifiedAt;
    }

    public void setVerifiedAt(Instant verifiedAt) {
        this.verifiedAt = verifiedAt;
    }

    public VerificationCodeType getVerificationCodeType() {
        return this.type;
    }

    public void setVerificationCodeType(VerificationCodeType type) {
        this.type = type;
    }
}