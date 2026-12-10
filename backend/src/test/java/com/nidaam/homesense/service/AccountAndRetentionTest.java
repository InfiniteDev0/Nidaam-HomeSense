package com.nidaam.homesense.service;

import com.nidaam.homesense.dto.Forms;
import com.nidaam.homesense.dto.Views;
import com.nidaam.homesense.model.entity.AppSetting;
import com.nidaam.homesense.model.entity.CustomerMetrics;
import com.nidaam.homesense.model.entity.PromoOffer;
import com.nidaam.homesense.model.entity.RetentionCampaign;
import com.nidaam.homesense.model.entity.User;
import com.nidaam.homesense.repository.ChurnRepositories;
import com.nidaam.homesense.repository.CustomerRepositories;
import com.nidaam.homesense.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AccountAndRetentionTest {

    private final UserRepository users = mock(UserRepository.class);
    private final AccountService accounts = new AccountService(users, mock(CustomerRepositories.Profiles.class), mock(CustomerRepositories.Metrics.class),
            mock(CustomerRepositories.Devices.class), new BCryptPasswordEncoder(4));

    private final ChurnRepositories.Campaigns campaigns = mock(ChurnRepositories.Campaigns.class);
    private final ChurnRepositories.Offers offers = mock(ChurnRepositories.Offers.class);
    private final ChurnRepositories.Predictions predictions = mock(ChurnRepositories.Predictions.class);
    private final CustomerRepositories.Settings settings = mock(CustomerRepositories.Settings.class);
    private final RetentionService retention = new RetentionService(campaigns, offers, predictions, settings);

    private static Forms.Registration registration(String email) {
        Forms.Registration form = new Forms.Registration();
        form.setFullName("Amina Warsame");
        form.setEmail(email);
        form.setPassword("Secret123");
        return form;
    }

    @Test
    void passwordIsStoredAsBcryptHashAndEmailIsNormalised() {
        when(users.existsByEmailIgnoreCase("amina@example.com")).thenReturn(false);
        when(users.save(any())).thenAnswer(call -> call.getArgument(0));

        User user = accounts.register(registration("  Amina@Example.com "));

        assertThat(user.getEmail()).isEqualTo("amina@example.com");
        assertThat(user.getPasswordHash()).startsWith("$2a$").doesNotContain("Secret123");
    }

    @Test
    void duplicateEmailIsRefused() {
        when(users.existsByEmailIgnoreCase("amina@example.com")).thenReturn(true);
        assertThatThrownBy(() -> accounts.register(registration("amina@example.com"))).isInstanceOf(AccountService.EmailTakenException.class);
        verify(users, never()).save(any());
    }

    @Test
    void fifthFailedLoginLocksTheAccount() {
        User user = new User();
        user.setFailedLoginAttempts(AccountService.MAX_FAILED_ATTEMPTS - 1);
        when(users.findByEmailIgnoreCase("a@b.c")).thenReturn(Optional.of(user));

        accounts.recordFailedLogin("a@b.c");

        assertThat(user.getLockedUntil()).isAfter(Instant.now());
        assertThat(user.getFailedLoginAttempts()).isZero();
    }

    @Test
    void customerMetricsTrackEveryOrder() {
        CustomerMetrics metrics = new CustomerMetrics(1L);
        Instant first = Instant.parse("2026-01-01T00:00:00Z");
        Instant second = Instant.parse("2026-02-01T00:00:00Z");
        metrics.recordOrder(new BigDecimal("100.00"), false, first);
        metrics.recordOrder(new BigDecimal("50.00"), true, second);

        assertThat(metrics.getTotalOrders()).isEqualTo(2);
        assertThat(metrics.getTotalSpent()).isEqualByComparingTo("150.00");
        assertThat(metrics.getAvgOrderValue()).isEqualByComparingTo("75.00");
        assertThat(metrics.getOffersRedeemed()).isEqualTo(1);
        assertThat(metrics.getFirstOrderAt()).isEqualTo(first);
        assertThat(metrics.getLastOrderAt()).isEqualTo(second);
    }

    private void automationEnabled(boolean enabled) {
        Map<String, String> values = Map.of("retention.auto.enabled", Boolean.toString(enabled), "retention.auto.high_discount", "15",
                "retention.auto.medium_discount", "0", "retention.auto.valid_days", "21", "retention.auto.cooldown_days", "30");
        when(settings.findAll()).thenReturn(values.entrySet().stream().map(e -> new AppSetting(e.getKey(), e.getValue())).toList());
    }

    @Test
    @SuppressWarnings("unchecked")
    void recentlyContactedCustomersAreSkipped() {
        automationEnabled(true);
        when(offers.findRecentlyOffered(anyCollection(), any())).thenReturn(List.of(2L));
        when(campaigns.save(any())).thenAnswer(call -> call.getArgument(0));
        Forms.Campaign form = new Forms.Campaign();
        form.setName("Win-back");

        Views.CampaignResult result = retention.launchManual(form, List.of(1L, 2L, 3L), "HIGH", 99L);

        assertThat(result.sent()).isEqualTo(2);
        assertThat(result.skipped()).isEqualTo(1);
        ArgumentCaptor<List<PromoOffer>> saved = ArgumentCaptor.forClass(List.class);
        verify(offers).saveAll(saved.capture());
        assertThat(saved.getValue()).extracting(PromoOffer::getUserId).containsExactly(1L, 3L);
        assertThat(saved.getValue()).extracting(PromoOffer::getCode).doesNotHaveDuplicates();
    }

    @Test
    void automationDoesNothingWhenSwitchedOff() {
        automationEnabled(false);
        assertThat(retention.runAutomated(1L)).isZero();
        verify(campaigns, never()).save(any(RetentionCampaign.class));
    }

    @Test
    void inventoryParsesTagsAndSpecifications() {
        assertThat(InventoryService.parseTags(" Solid Wood, small-spaces,, Solid Wood")).containsExactly("solid-wood", "small-spaces");
        assertThat(InventoryService.parseSpecs("Width: 180 cm\nNo colon here\nMax. load: 120 kg")).containsEntry("Width", "180 cm").containsEntry("Max load", "120 kg").hasSize(2);
    }

    @Test
    void userAgentsAreClassified() {
        String iphone = "Mozilla/5.0 (iPhone; CPU iPhone OS 17_0 like Mac OS X) AppleWebKit/605 Version/17.0 Mobile/15E148 Safari/604.1";
        String edge = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/120.0 Safari/537.36 Edg/120.0";
        assertThat(UserAgents.deviceType(iphone)).isEqualTo("Mobile");
        assertThat(UserAgents.operatingSystem(iphone)).isEqualTo("iOS");
        assertThat(UserAgents.browser(edge)).isEqualTo("Edge");
        assertThat(UserAgents.deviceType(edge)).isEqualTo("Desktop");
        assertThat(UserAgents.deviceType(null)).isEqualTo("Desktop");
    }
}
