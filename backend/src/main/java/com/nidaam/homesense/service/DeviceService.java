package com.nidaam.homesense.service;

import com.nidaam.homesense.model.entity.UserDevice;
import com.nidaam.homesense.repository.CustomerRepositories;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.HexFormat;

/**
 * Counts the devices a customer signs in from. The storefront keeps a long-lived random
 * key in each browser and forwards it; only its SHA-256 hash is stored.
 */
@Service
public class DeviceService {

    private final CustomerRepositories.Devices devices;

    public DeviceService(CustomerRepositories.Devices devices) {
        this.devices = devices;
    }

    @Transactional
    public void recordLogin(Long userId, String deviceKey, String userAgent) {
        if (deviceKey == null || deviceKey.length() < 16) {
            return;
        }
        String hash = sha256(deviceKey);
        devices.findByUserIdAndDeviceKeyHash(userId, hash).ifPresentOrElse(
                device -> device.setLastSeenAt(Instant.now()),
                () -> devices.save(new UserDevice(userId, hash, UserAgents.deviceType(userAgent), UserAgents.browser(userAgent), UserAgents.operatingSystem(userAgent))));
    }

    private static String sha256(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
