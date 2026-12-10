package com.nidaam.homesense.service;

import com.nidaam.homesense.dto.Forms;
import com.nidaam.homesense.dto.Views;
import com.nidaam.homesense.model.entity.CustomerMetrics;
import com.nidaam.homesense.model.entity.CustomerProfile;
import com.nidaam.homesense.model.entity.User;
import com.nidaam.homesense.repository.CustomerRepositories;
import com.nidaam.homesense.repository.UserRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.Period;
import java.time.ZoneOffset;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Registration, sign-in bookkeeping and customer profiles. */
@Service
public class AccountService {

    static final int MAX_FAILED_ATTEMPTS = 5;
    static final Duration LOCK_DURATION = Duration.ofMinutes(15);

    public static final class EmailTakenException extends RuntimeException {
    }

    private final UserRepository users;
    private final CustomerRepositories.Profiles profiles;
    private final CustomerRepositories.Metrics metrics;
    private final CustomerRepositories.Devices devices;
    private final PasswordEncoder passwordEncoder;

    public AccountService(UserRepository users, CustomerRepositories.Profiles profiles, CustomerRepositories.Metrics metrics,
                          CustomerRepositories.Devices devices, PasswordEncoder passwordEncoder) {
        this.users = users;
        this.profiles = profiles;
        this.metrics = metrics;
        this.devices = devices;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional
    public User register(Forms.Registration form) {
        String email = form.getEmail().trim().toLowerCase();
        if (users.existsByEmailIgnoreCase(email)) {
            throw new EmailTakenException();
        }
        User user = new User();
        user.setEmail(email);
        user.setFullName(form.getFullName().trim());
        user.setPasswordHash(passwordEncoder.encode(form.getPassword()));
        user.setCreatedAt(Instant.now());
        user.setPreferredCategories(new HashSet<>(form.getPreferredCategories()));
        users.save(user);

        CustomerProfile profile = new CustomerProfile(user.getId());
        profile.setGender(blankToNull(form.getGender()));
        profile.setDateOfBirth(form.getDateOfBirth());
        profile.setMaritalStatus(blankToNull(form.getMaritalStatus()));
        profile.setCity(blankToNull(form.getCity()));
        profiles.save(profile);
        metrics.save(new CustomerMetrics(user.getId()));
        return user;
    }

    @Transactional
    public void recordSuccessfulLogin(Long userId) {
        users.findById(userId).ifPresent(user -> {
            user.setFailedLoginAttempts(0);
            user.setLockedUntil(null);
            user.setLastLoginAt(Instant.now());
        });
    }

    @Transactional
    public void recordFailedLogin(String email) {
        if (email == null) {
            return;
        }
        users.findByEmailIgnoreCase(email.trim()).ifPresent(user -> {
            int attempts = user.getFailedLoginAttempts() + 1;
            if (attempts >= MAX_FAILED_ATTEMPTS) {
                user.setLockedUntil(Instant.now().plus(LOCK_DURATION));
                attempts = 0;
            }
            user.setFailedLoginAttempts(attempts);
        });
    }

    @Transactional(readOnly = true)
    public Views.ProfileView profile(Long userId) {
        User user = users.findById(userId).orElseThrow();
        CustomerProfile profile = profiles.findById(userId).orElseGet(() -> new CustomerProfile(userId));
        CustomerMetrics customerMetrics = metrics.findById(userId).orElseGet(() -> new CustomerMetrics(userId));
        long tenureDays = Duration.between(user.getCreatedAt(), Instant.now()).toDays();
        Set<String> preferred = new HashSet<>(user.getPreferredCategories());
        Integer age = profile.getDateOfBirth() == null ? null : Period.between(profile.getDateOfBirth(), LocalDate.now(ZoneOffset.UTC)).getYears();
        return new Views.ProfileView(user, profile, customerMetrics, devices.findByUserIdOrderByLastSeenAtDesc(userId), preferred, tenureDays, tenureLabel(user.getCreatedAt()), age);
    }

    @Transactional(readOnly = true)
    public List<String> preferredCategories(Long userId) {
        return users.findById(userId).map(user -> List.copyOf(user.getPreferredCategories())).orElse(List.of());
    }

    @Transactional
    public void updateProfile(Long userId, Forms.Profile form) {
        User user = users.findById(userId).orElseThrow();
        user.setFullName(form.getFullName().trim());
        user.setPreferredCategories(new HashSet<>(form.getPreferredCategories()));
        CustomerProfile profile = profiles.findById(userId).orElseGet(() -> new CustomerProfile(userId));
        profile.setGender(blankToNull(form.getGender()));
        profile.setDateOfBirth(form.getDateOfBirth());
        profile.setMaritalStatus(blankToNull(form.getMaritalStatus()));
        profile.setPhone(blankToNull(form.getPhone()));
        profile.setAddressLine(blankToNull(form.getAddressLine()));
        profile.setCity(blankToNull(form.getCity()));
        profile.setUpdatedAt(Instant.now());
        profiles.save(profile);
    }

    static String tenureLabel(Instant registeredAt) {
        Period period = Period.between(registeredAt.atZone(ZoneOffset.UTC).toLocalDate(), LocalDate.now(ZoneOffset.UTC));
        if (period.getYears() > 0) {
            String years = period.getYears() + (period.getYears() == 1 ? " year" : " years");
            return period.getMonths() > 0 ? years + ", " + period.getMonths() + (period.getMonths() == 1 ? " month" : " months") : years;
        }
        if (period.getMonths() > 0) {
            return period.getMonths() + (period.getMonths() == 1 ? " month" : " months");
        }
        return period.getDays() == 0 ? "Joined today" : period.getDays() + (period.getDays() == 1 ? " day" : " days");
    }

    private static String blankToNull(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }
}
