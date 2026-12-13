package com.zora.zora.auth.model;

import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Column;
import org.springframework.data.relational.core.mapping.Table;


import java.time.Instant;
import java.util.UUID;

@Table("devices")
public class Device {
    
    @Id 
    private UUID id;

    @Column("device_name")
    private String deviceName;

    @Column("device_type")
    private DeviceKind deviceKind;

    @Column("created_at")
    private Instant createdAt;

    @Column("last_seen_at")
    private Instant lastSeenAt;

    public Device() {}

    public UUID getId() {
        return this.id;
    }

    public void setId(UUID id) {
        this.id = id;
    }

    public String getDeviceName() {
        return this.deviceName;
    }

    public void setDeviceName(String deviceName) {
        this.deviceName = deviceName;
    }

    public DeviceKind getDeviceKind() {
        return this.deviceKind;
    }

    public void setDeviceKind(DeviceKind deviceKind) {
        this.deviceKind = deviceKind;
    }

    public Instant getCreatedAt() {
        return this.createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }

    public Instant getLastSeenAt() {
        return this.lastSeenAt;
    }

    public void setLastSeenAt(Instant lastSeenAt) {
        this.lastSeenAt = lastSeenAt;
    }
    
}
