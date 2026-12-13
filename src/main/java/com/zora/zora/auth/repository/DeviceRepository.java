package com.zora.zora.auth.repository;

import com.zora.zora.auth.model.Device;
import org.springframework.data.jdbc.repository.query.Query;
import org.springframework.data.repository.CrudRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository 
public interface DeviceRepository extends CrudRepository<Device, UUID> {
    @Query("SELECT * FROM devices WHERE id = :deviceId FOR UPDATE")
    Optional<Device> findByIdForUpdate(UUID deviceId);
}
