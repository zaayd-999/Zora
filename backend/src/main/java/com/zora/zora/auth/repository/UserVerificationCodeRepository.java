package com.zora.zora.auth.repository;

import org.springframework.data.repository.CrudRepository;
import org.springframework.data.jdbc.repository.query.Query;

import com.zora.zora.auth.model.UserVerificationCode;

import java.util.Optional;
import java.util.UUID;

public interface UserVerificationCodeRepository extends CrudRepository<UserVerificationCode, UUID> {

    @Query("""
            SELECT * FROM user_verification_codes
            WHERE user_id = :userId AND type = 'PASSWORD_RECOVERY'
            ORDER BY issued_at DESC LIMIT 1
            """)
    Optional<UserVerificationCode> findLatestPasswordRecoveryCode(UUID userId);

}
