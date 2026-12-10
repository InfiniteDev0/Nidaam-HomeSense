package com.nidaam.homesense.model.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "user_devices")
public class UserDevice {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id")
    private Long userId;

    @Column(name = "device_key_hash", columnDefinition = "char(64)")
    private String deviceKeyHash;

    @Column(name = "device_type")
    private String deviceType;

    private String browser;

    private String os;

    @Column(name = "first_seen_at")
    private Instant firstSeenAt;

    @Column(name = "last_seen_at")
    private Instant lastSeenAt;

    protected UserDevice() {
    }

    public UserDevice(Long userId, String deviceKeyHash, String deviceType, String browser, String os) {
        this.userId = userId;
        this.deviceKeyHash = deviceKeyHash;
        this.deviceType = deviceType;
        this.browser = browser;
        this.os = os;
        this.firstSeenAt = Instant.now();
        this.lastSeenAt = this.firstSeenAt;
    }

    public Long getId() { return id; }
    public Long getUserId() { return userId; }
    public String getDeviceKeyHash() { return deviceKeyHash; }
    public String getDeviceType() { return deviceType; }
    public String getBrowser() { return browser; }
    public String getOs() { return os; }
    public Instant getFirstSeenAt() { return firstSeenAt; }
    public Instant getLastSeenAt() { return lastSeenAt; }
    public void setLastSeenAt(Instant lastSeenAt) { this.lastSeenAt = lastSeenAt; }
}
