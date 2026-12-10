package com.nidaam.homesense.service;

import com.nidaam.homesense.dto.Forms;
import com.nidaam.homesense.dto.Views;
import com.nidaam.homesense.model.entity.AppSetting;
import com.nidaam.homesense.model.entity.Enums;
import com.nidaam.homesense.model.entity.PromoOffer;
import com.nidaam.homesense.model.entity.RetentionCampaign;
import com.nidaam.homesense.repository.ChurnRepositories;
import com.nidaam.homesense.repository.CustomerRepositories;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/** Promotional discount alerts sent to customers the churn model flags. */
@Service
public class RetentionService {

    private static final String KEY_ENABLED = "retention.auto.enabled";
    private static final String KEY_HIGH = "retention.auto.high_discount";
    private static final String KEY_MEDIUM = "retention.auto.medium_discount";
    private static final String KEY_VALID = "retention.auto.valid_days";
    private static final String KEY_COOLDOWN = "retention.auto.cooldown_days";
    private static final String ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final String AUTOMATED_MESSAGE = "It has been a while. Enjoy a private discount on your next piece for your home.";

    private final ChurnRepositories.Campaigns campaigns;
    private final ChurnRepositories.Offers offers;
    private final ChurnRepositories.Predictions predictions;
    private final CustomerRepositories.Settings settings;
    private final SecureRandom random = new SecureRandom();

    public RetentionService(ChurnRepositories.Campaigns campaigns, ChurnRepositories.Offers offers, ChurnRepositories.Predictions predictions,
                            CustomerRepositories.Settings settings) {
        this.campaigns = campaigns;
        this.offers = offers;
        this.predictions = predictions;
        this.settings = settings;
    }

    @Transactional(readOnly = true)
    public Views.RetentionSettings settings() {
        Map<String, String> values = settings.findAll().stream().collect(Collectors.toMap(AppSetting::getKey, AppSetting::getValue));
        return new Views.RetentionSettings(Boolean.parseBoolean(values.getOrDefault(KEY_ENABLED, "false")),
                Integer.parseInt(values.getOrDefault(KEY_HIGH, "15")), Integer.parseInt(values.getOrDefault(KEY_MEDIUM, "0")),
                Integer.parseInt(values.getOrDefault(KEY_VALID, "21")), Integer.parseInt(values.getOrDefault(KEY_COOLDOWN, "30")));
    }

    @Transactional
    public void updateSettings(Forms.AutomationSettings form) {
        put(KEY_ENABLED, Boolean.toString(form.isEnabled()));
        put(KEY_HIGH, form.getHighDiscount().toString());
        put(KEY_MEDIUM, form.getMediumDiscount().toString());
        put(KEY_VALID, form.getValidDays().toString());
        put(KEY_COOLDOWN, form.getCooldownDays().toString());
    }

    private void put(String key, String value) {
        AppSetting setting = settings.findById(key).orElseGet(() -> new AppSetting(key, value));
        setting.setValue(value);
        settings.save(setting);
    }

    /** Sends a campaign to the selected customers, skipping anyone offered something recently. */
    @Transactional
    public Views.CampaignResult launchManual(Forms.Campaign form, Collection<Long> customerIds, String targetRisk, Long adminId) {
        int cooldown = settings().cooldownDays();
        return launch(form.getName().trim(), targetRisk, form.getDiscountPercent(), form.getMessage().trim(), form.getValidDays(),
                Enums.CampaignTrigger.MANUAL, adminId, customerIds, cooldown);
    }

    /** Automatic step after each scoring run. Returns the number of offers created. */
    @Transactional
    public int runAutomated(Long runId) {
        Views.RetentionSettings current = settings();
        if (!current.enabled()) {
            return 0;
        }
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        int created = 0;
        if (current.highDiscount() > 0) {
            created += launch("Automated win-back, high risk, " + today, "HIGH", current.highDiscount(), AUTOMATED_MESSAGE, current.validDays(),
                    Enums.CampaignTrigger.AUTOMATED, null, predictions.findUserIds(runId, Enums.RiskLevel.HIGH), current.cooldownDays()).sent();
        }
        if (current.mediumDiscount() > 0) {
            created += launch("Automated nudge, medium risk, " + today, "MEDIUM", current.mediumDiscount(), AUTOMATED_MESSAGE, current.validDays(),
                    Enums.CampaignTrigger.AUTOMATED, null, predictions.findUserIds(runId, Enums.RiskLevel.MEDIUM), current.cooldownDays()).sent();
        }
        return created;
    }

    private Views.CampaignResult launch(String name, String targetRisk, int discount, String message, int validDays, Enums.CampaignTrigger trigger,
                                        Long adminId, Collection<Long> customerIds, int cooldownDays) {
        Set<Long> targets = new LinkedHashSet<>(customerIds);
        if (targets.isEmpty()) {
            return new Views.CampaignResult(0, 0);
        }
        Instant now = Instant.now();
        Set<Long> recentlyOffered = new HashSet<>(offers.findRecentlyOffered(targets, now.minus(Duration.ofDays(cooldownDays))));
        List<Long> recipients = targets.stream().filter(id -> !recentlyOffered.contains(id)).toList();
        int skipped = targets.size() - recipients.size();
        if (recipients.isEmpty()) {
            return new Views.CampaignResult(0, skipped);
        }
        RetentionCampaign campaign = campaigns.save(new RetentionCampaign(name, targetRisk, discount, message, validDays, trigger, adminId));
        Instant expires = now.plus(Duration.ofDays(validDays));
        List<PromoOffer> created = new ArrayList<>(recipients.size());
        for (Long userId : recipients) {
            created.add(new PromoOffer(newCode(discount), userId, campaign.getId(), discount, message, expires));
        }
        offers.saveAll(created);
        campaign.setRecipientsCount(recipients.size());
        return new Views.CampaignResult(recipients.size(), skipped);
    }

    private String newCode(int discount) {
        StringBuilder code = new StringBuilder("NH").append(discount).append('-');
        for (int i = 0; i < 8; i++) {
            code.append(ALPHABET.charAt(random.nextInt(ALPHABET.length())));
        }
        return code.toString();
    }

    @Transactional(readOnly = true)
    public List<Views.CampaignRow> recentCampaigns() {
        return campaigns.findTop20ByOrderByIdDesc().stream().map(campaign -> {
            long redeemed = offers.countByCampaignIdAndStatus(campaign.getId(), Enums.OfferStatus.REDEEMED);
            int rate = campaign.getRecipientsCount() == 0 ? 0 : Math.round(100f * redeemed / campaign.getRecipientsCount());
            return new Views.CampaignRow(campaign.getId(), campaign.getName(), campaign.getTargetRisk(), campaign.getDiscountPercent(),
                    campaign.getTriggerType(), campaign.getRecipientsCount(), redeemed, rate, campaign.getCreatedAt());
        }).toList();
    }

    // ------------------------------------------------------- customer-facing alerts
    @Transactional(readOnly = true)
    public List<PromoOffer> activeOffers(Long userId) {
        Instant now = Instant.now();
        return offers.findByUserIdAndStatusOrderByCreatedAtDesc(userId, Enums.OfferStatus.ACTIVE).stream().filter(o -> o.isUsable(now)).toList();
    }

    @Transactional(readOnly = true)
    public List<PromoOffer> offerHistory(Long userId) {
        return offers.findTop20ByUserIdOrderByCreatedAtDesc(userId);
    }

    @Transactional(readOnly = true)
    public long unreadCount(Long userId) {
        return offers.countByUserIdAndStatusAndReadFalseAndExpiresAtAfter(userId, Enums.OfferStatus.ACTIVE, Instant.now());
    }

    @Transactional
    public void markAllRead(Long userId) {
        offers.markAllRead(userId);
    }

    @Scheduled(cron = "0 0 * * * *")
    @Transactional
    public void expireOverdueOffers() {
        offers.expireOverdue(Instant.now());
    }

    /** Which of the given customers currently hold a usable offer. */
    @Transactional(readOnly = true)
    public Set<Long> withActiveOffer(Collection<Long> userIds) {
        if (userIds.isEmpty()) {
            return Set.of();
        }
        return new HashSet<>(offers.findHoldingActive(userIds, Instant.now()));
    }
}
