package com.nidaam.homesense.model.entity;

/** Value sets shared by the JPA entities. */
public final class Enums {

    private Enums() {
    }

    public enum Role { CUSTOMER, ADMIN }

    public enum OrderStatus { CONFIRMED, DELIVERED, CANCELLED }

    public enum PaymentStatus { PENDING, PAID, REFUNDED, VOIDED }

    public enum RiskLevel { HIGH, MEDIUM, LOW }

    public enum OfferStatus { ACTIVE, REDEEMED, EXPIRED }

    public enum CampaignTrigger { MANUAL, AUTOMATED }

    public enum RunTrigger { MANUAL, SCHEDULED, STARTUP }

    public enum RunStatus { RUNNING, COMPLETED, FAILED }

    public enum PaymentMethod {
        CASH_ON_DELIVERY("Cash on delivery"),
        MOBILE_MONEY("Mobile money"),
        CARD("Card");

        private final String label;

        PaymentMethod(String label) {
            this.label = label;
        }

        public String getLabel() {
            return label;
        }
    }
}
