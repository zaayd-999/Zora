package com.zora.zora.auth.repository;

import com.zora.zora.auth.model.User;
import org.springframework.data.jdbc.repository.query.Query;
import org.springframework.data.repository.CrudRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface UserRepository extends CrudRepository<User, UUID> {

    Optional<User> findByUsername(String username);

    Optional<User> findByEmail(String email);

    @Query("SELECT * FROM users WHERE id = :userId FOR UPDATE")
    Optional<User> findByIdForUpdate(UUID userId);

    boolean existsByUsername(String username);

    boolean existsByEmail(String email);

}
