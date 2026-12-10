package com.nidaam.homesense.service;

import com.mongodb.client.result.UpdateResult;
import com.nidaam.homesense.dto.Forms;
import com.nidaam.homesense.model.document.Product;
import com.nidaam.homesense.model.entity.Cart;
import com.nidaam.homesense.model.entity.CartItem;
import com.nidaam.homesense.model.entity.Enums;
import com.nidaam.homesense.model.entity.Payment;
import com.nidaam.homesense.model.entity.PromoOffer;
import com.nidaam.homesense.repository.CatalogRepositories;
import com.nidaam.homesense.repository.ChurnRepositories;
import com.nidaam.homesense.repository.CustomerRepositories;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class CheckoutServiceTest {

    private static final long USER = 7L;

    private final CustomerRepositories.Carts carts = mock(CustomerRepositories.Carts.class);
    private final CustomerRepositories.Orders orders = mock(CustomerRepositories.Orders.class);
    private final CustomerRepositories.Metrics metrics = mock(CustomerRepositories.Metrics.class);
    private final CustomerRepositories.Payments payments = mock(CustomerRepositories.Payments.class);
    private final ChurnRepositories.Offers offers = mock(ChurnRepositories.Offers.class);
    private final CatalogRepositories.Products products = mock(CatalogRepositories.Products.class);
    private final MongoTemplate mongo = mock(MongoTemplate.class);
    private CheckoutService service;

    @BeforeEach
    void setUp() {
        PlatformTransactionManager manager = mock(PlatformTransactionManager.class);
        when(manager.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        service = new CheckoutService(mock(CartService.class), carts, orders, metrics, payments, offers, products, mongo, new TransactionTemplate(manager));
        when(metrics.findById(USER)).thenReturn(Optional.empty());
    }

    private static Product product(String id, double price) {
        Product product = new Product();
        product.setId(id);
        product.setName(id);
        product.setCategory("bedroom");
        product.setPrice(price);
        product.setStock(5);
        return product;
    }

    private Cart cartWith(String... productIds) {
        Cart cart = new Cart(USER);
        for (String id : productIds) {
            cart.getItems().add(new CartItem(cart, id, 1));
        }
        when(carts.lockByUserId(USER)).thenReturn(Optional.of(cart));
        return cart;
    }

    private static Forms.Checkout form(String offerCode) {
        Forms.Checkout form = new Forms.Checkout();
        form.setShipFullName("Amina");
        form.setShipPhone("1");
        form.setShipAddress("Road");
        form.setShipCity("Hargeisa");
        form.setOfferCode(offerCode);
        return form;
    }

    private void stockUpdatesSucceed() {
        when(mongo.updateFirst(any(Query.class), any(Update.class), eq(Product.class))).thenReturn(UpdateResult.acknowledged(1, 1L, null));
    }

    @Test
    void cashOnDeliveryIsRecordedAsAPendingPayment() {
        cartWith("A");
        when(products.findAllById(any())).thenReturn(List.of(product("A", 120)));
        stockUpdatesSucceed();

        service.placeOrder(USER, form(null));

        ArgumentCaptor<Payment> saved = ArgumentCaptor.forClass(Payment.class);
        verify(payments).save(saved.capture());
        assertThat(saved.getValue().getStatus()).isEqualTo(Enums.PaymentStatus.PENDING);
        assertThat(saved.getValue().getAmount()).isEqualByComparingTo("159.00");
        assertThat(saved.getValue().getReference()).startsWith("PAY-");
    }

    @Test
    void cardPaymentIsTakenAtCheckoutAndRefundedOnCancel() {
        Payment payment = new Payment(1L, Enums.PaymentMethod.CARD, new BigDecimal("80.00"), "PAY-TEST", Instant.now());
        assertThat(payment.getStatus()).isEqualTo(Enums.PaymentStatus.PAID);
        payment.markCancelled(Instant.now());
        assertThat(payment.getStatus()).isEqualTo(Enums.PaymentStatus.REFUNDED);

        Payment cash = new Payment(2L, Enums.PaymentMethod.CASH_ON_DELIVERY, new BigDecimal("80.00"), "PAY-CASH", Instant.now());
        cash.markCancelled(Instant.now());
        assertThat(cash.getStatus()).isEqualTo(Enums.PaymentStatus.VOIDED);
    }

    @Test
    void deliveryIsFreeFromFiveHundredDollars() {
        assertThat(CheckoutService.shippingFor(new BigDecimal("499.99"))).isEqualByComparingTo("39.00");
        assertThat(CheckoutService.shippingFor(new BigDecimal("500.00"))).isEqualByComparingTo("0");
    }

    @Test
    void discountIsRoundedToCents() {
        PromoOffer offer = new PromoOffer("C", USER, 1L, 15, "m", Instant.now().plusSeconds(60));
        assertThat(CheckoutService.discountOn(new BigDecimal("99.99"), offer)).isEqualByComparingTo("15.00");
        assertThat(CheckoutService.discountOn(new BigDecimal("99.99"), null)).isEqualByComparingTo("0");
    }

    @Test
    void placesOrderWithServerSidePricesAndClearsTheCart() {
        Cart cart = cartWith("A", "B");
        when(products.findAllById(any())).thenReturn(List.of(product("A", 400), product("B", 300)));
        stockUpdatesSucceed();

        CheckoutService.PlacedOrder placed = service.placeOrder(USER, form(null));

        assertThat(placed.order().getTotal()).isEqualByComparingTo("700");
        assertThat(placed.order().getShippingFee()).isEqualByComparingTo("0");
        assertThat(placed.items()).hasSize(2);
        assertThat(cart.getItems()).isEmpty();
        verify(metrics).save(any());
    }

    @Test
    void emptyCartIsRefused() {
        cartWith();
        assertThatThrownBy(() -> service.placeOrder(USER, form(null))).isInstanceOf(CheckoutService.CheckoutException.class);
        verify(orders, never()).save(any());
    }

    @Test
    void soldOutItemReleasesEverythingAlreadyReserved() {
        Cart cart = cartWith("A", "B");
        when(products.findAllById(any())).thenReturn(List.of(product("A", 400), product("B", 300)));
        when(mongo.updateFirst(any(Query.class), any(Update.class), eq(Product.class)))
                .thenReturn(UpdateResult.acknowledged(1, 1L, null))   // A reserved
                .thenReturn(UpdateResult.acknowledged(0, 0L, null))   // B sold out
                .thenReturn(UpdateResult.acknowledged(1, 1L, null));  // A released

        assertThatThrownBy(() -> service.placeOrder(USER, form(null)))
                .isInstanceOf(CheckoutService.CheckoutException.class).hasMessageContaining("sold out");

        ArgumentCaptor<Update> updates = ArgumentCaptor.forClass(Update.class);
        verify(mongo, times(3)).updateFirst(any(Query.class), updates.capture(), eq(Product.class));
        assertThat(updates.getAllValues().get(2).getUpdateObject().toJson()).contains("\"stock\": 1");
        verify(orders, never()).save(any());
        assertThat(cart.getItems()).hasSize(2);
    }

    @Test
    void databaseFailureReleasesReservedStock() {
        cartWith("A");
        when(products.findAllById(any())).thenReturn(List.of(product("A", 400)));
        stockUpdatesSucceed();
        when(orders.save(any())).thenThrow(new IllegalStateException("MySQL is down"));

        assertThatThrownBy(() -> service.placeOrder(USER, form(null))).isInstanceOf(IllegalStateException.class);

        verify(mongo, times(2)).updateFirst(any(Query.class), any(Update.class), eq(Product.class));
    }

    @Test
    void offerBelongingToAnotherCustomerIsRefused() {
        cartWith("A");
        when(offers.findByCodeAndUserId("STOLEN", USER)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.placeOrder(USER, form("stolen"))).isInstanceOf(CheckoutService.CheckoutException.class);
        verify(mongo, never()).updateFirst(any(Query.class), any(Update.class), eq(Product.class));
    }

    @Test
    void expiredOfferIsRefused() {
        cartWith("A");
        PromoOffer expired = new PromoOffer("OLD", USER, 1L, 10, "m", Instant.now().minusSeconds(60));
        when(offers.findByCodeAndUserId("OLD", USER)).thenReturn(Optional.of(expired));

        assertThatThrownBy(() -> service.placeOrder(USER, form("OLD"))).isInstanceOf(CheckoutService.CheckoutException.class);
    }

    @Test
    void validOfferIsRedeemedAndDiscounted() {
        cartWith("A");
        when(products.findAllById(any())).thenReturn(List.of(product("A", 400)));
        stockUpdatesSucceed();
        PromoOffer offer = new PromoOffer("GOOD", USER, 1L, 10, "m", Instant.now().plusSeconds(600));
        when(offers.findByCodeAndUserId("GOOD", USER)).thenReturn(Optional.of(offer));

        CheckoutService.PlacedOrder placed = service.placeOrder(USER, form("good"));

        assertThat(placed.order().getDiscountAmount()).isEqualByComparingTo("40.00");
        assertThat(placed.order().getTotal()).isEqualByComparingTo("399.00"); // 400 - 40 + 39 delivery
        assertThat(offer.isUsable(Instant.now())).isFalse();
        verify(mongo, atLeastOnce()).updateFirst(any(Query.class), any(Update.class), eq(Product.class));
    }
}
