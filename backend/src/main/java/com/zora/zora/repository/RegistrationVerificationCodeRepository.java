package com.zora.zora.repository;

import com.zora.zora.model.RegistrationVerificationCode;
import org.springframework.data.repository.CrudRepository;

import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

public interface RegistrationVerificationCodeRepository
        extends CrudRepository<RegistrationVerificationCode, UUID> {

    boolean existsByEmailAndPurposeAndIssuedAtAfter(
            String email,
            String purpose,
            OffsetDateTime issuedAfter
    );

    Optional<RegistrationVerificationCode> findFirstByEmailAndPurposeAndUsedAtIsNullAndExpiresAtAfterOrderByIssuedAtDesc(
            String email,
            String purpose,
            OffsetDateTime now
    );
}
