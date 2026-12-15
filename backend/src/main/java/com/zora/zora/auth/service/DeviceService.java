package com.zora.zora.auth.service;

import com.zora.zora.auth.model.DeviceKind;
import com.zora.zora.auth.model.Device;
import com.zora.zora.auth.repository.DeviceRepository;
import org.springframework.beans.factory.config.ConfigurableBeanFactory;
import org.springframework.context.annotation.Scope;
import org.springframework.data.jdbc.core.JdbcAggregateTemplate;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.UUID;

@Service
@Scope(ConfigurableBeanFactory.SCOPE_SINGLETON)
public class DeviceService {

    private final DeviceRepository deviceRepository;
    private final JdbcAggregateTemplate jdbcAggregateTemplate;

    public DeviceService(DeviceRepository deviceRepository, JdbcAggregateTemplate jdbcAggregateTemplate) {
        this.deviceRepository = deviceRepository;
        this.jdbcAggregateTemplate = jdbcAggregateTemplate;
    }

    Device findOrCreateDevice(UUID deviceId) {
        Device device = deviceId == null ? null
                : deviceRepository.findByIdForUpdate(deviceId).orElse(null);
        Instant now = Instant.now();
        if (device != null) {
            device.setLastSeenAt(now);
            return deviceRepository.save(device);
        }

        device = new Device();
        device.setId(UUID.randomUUID());
        device.setDeviceName("Browser");
        device.setDeviceKind(DeviceKind.OTHER);
        device.setCreatedAt(now);
        device.setLastSeenAt(now);
        return jdbcAggregateTemplate.insert(device);
    }
}
