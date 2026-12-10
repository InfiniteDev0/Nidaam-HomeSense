package com.nidaam.homesense.repository;

import com.nidaam.homesense.model.entity.ChurnPrediction;
import com.nidaam.homesense.model.entity.Enums;
import com.nidaam.homesense.model.entity.PromoOffer;
import com.nidaam.homesense.model.entity.RetentionCampaign;
import com.nidaam.homesense.model.entity.ScoringRun;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

/** Spring Data repositories for churn scoring and retention. */
public final class ChurnRepositories {

    private ChurnRepositories() {
    }

    public interface Runs extends JpaRepository<ScoringRun, Long> {
        Optional<ScoringRun> findFirstByStatusOrderByIdDesc(Enums.RunStatus status);

        List<ScoringRun> findTop10ByOrderByIdDesc();

        boolean existsByStatus(Enums.RunStatus status);
    }

    public interface Predictions extends JpaRepository<ChurnPrediction, Long> {

        String FILTER = """
                where p.runId = :runId
                  and (:risk is null or p.riskLevel = :risk)
                  and p.probability >= :minProbability
                  and (:search is null or lower(u.fullName) like :search or lower(u.email) like :search)
                  and (:activeOnly = false or p.daysInactive <= 90)
                """;

        @Query(value = "select p from ChurnPrediction p join fetch p.user u " + FILTER + " order by p.probability desc",
                countQuery = "select count(p) from ChurnPrediction p join p.user u " + FILTER)
        Page<ChurnPrediction> search(Long runId, Enums.RiskLevel risk, BigDecimal minProbability, String search, boolean activeOnly, Pageable pageable);

        @Query("select u.id from ChurnPrediction p join p.user u " + FILTER)
        List<Long> searchIds(Long runId, Enums.RiskLevel risk, BigDecimal minProbability, String search, boolean activeOnly);

        @Query("select p.user.id from ChurnPrediction p where p.runId = :runId and p.riskLevel = :risk")
        List<Long> findUserIds(Long runId, Enums.RiskLevel risk);

        @Query("select p from ChurnPrediction p where p.runId = :runId and p.user.id = :userId")
        Optional<ChurnPrediction> findForUser(Long runId, Long userId);
    }

    public interface Campaigns extends JpaRepository<RetentionCampaign, Long> {
        List<RetentionCampaign> findTop20ByOrderByIdDesc();
    }

    public interface Offers extends JpaRepository<PromoOffer, Long> {
        List<PromoOffer> findByUserIdAndStatusOrderByCreatedAtDesc(Long userId, Enums.OfferStatus status);

        List<PromoOffer> findTop20ByUserIdOrderByCreatedAtDesc(Long userId);

        Optional<PromoOffer> findByCodeAndUserId(String code, Long userId);

        long countByUserIdAndStatusAndReadFalseAndExpiresAtAfter(Long userId, Enums.OfferStatus status, Instant at);

        long countByCampaignIdAndStatus(Long campaignId, Enums.OfferStatus status);

        @Query("select distinct o.userId from PromoOffer o where o.userId in :userIds and o.createdAt >= :since")
        List<Long> findRecentlyOffered(Collection<Long> userIds, Instant since);

        @Query("""
                select distinct o.userId from PromoOffer o
                where o.userId in :userIds and o.expiresAt > :now
                  and o.status = com.nidaam.homesense.model.entity.Enums$OfferStatus.ACTIVE
                """)
        List<Long> findHoldingActive(Collection<Long> userIds, Instant now);

        @Modifying
        @Query("update PromoOffer o set o.read = true where o.userId = :userId and o.read = false")
        int markAllRead(Long userId);

        @Modifying
        @Query("""
                update PromoOffer o set o.status = com.nidaam.homesense.model.entity.Enums$OfferStatus.EXPIRED
                where o.status = com.nidaam.homesense.model.entity.Enums$OfferStatus.ACTIVE and o.expiresAt <= :now
                """)
        int expireOverdue(Instant now);
    }
}
