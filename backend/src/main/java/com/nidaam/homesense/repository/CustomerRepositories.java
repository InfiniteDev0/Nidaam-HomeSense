package com.nidaam.homesense.repository;

import com.nidaam.homesense.model.entity.AppSetting;
import com.nidaam.homesense.model.entity.Cart;
import com.nidaam.homesense.model.entity.CustomerMetrics;
import com.nidaam.homesense.model.entity.CustomerProfile;
import com.nidaam.homesense.model.entity.Order;
import com.nidaam.homesense.model.entity.Payment;
import com.nidaam.homesense.model.entity.UserDevice;
import com.nidaam.homesense.model.entity.WishlistItem;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

/** Small Spring Data repositories for customer-owned tables. */
public final class CustomerRepositories {

    private CustomerRepositories() {
    }

    public interface Profiles extends JpaRepository<CustomerProfile, Long> {
    }

    public interface Metrics extends JpaRepository<CustomerMetrics, Long> {
    }

    public interface Devices extends JpaRepository<UserDevice, Long> {
        Optional<UserDevice> findByUserIdAndDeviceKeyHash(Long userId, String deviceKeyHash);

        List<UserDevice> findByUserIdOrderByLastSeenAtDesc(Long userId);
    }

    public interface Carts extends JpaRepository<Cart, Long> {
        @EntityGraph(attributePaths = "items")
        Optional<Cart> findByUserId(Long userId);

        @Query("select coalesce(sum(i.quantity), 0) from Cart c join c.items i where c.userId = :userId")
        int countItems(Long userId);

        /** Serialises checkouts per customer, so a double submit cannot place two orders. */
        @Lock(LockModeType.PESSIMISTIC_WRITE)
        @Query("select c from Cart c where c.userId = :userId")
        Optional<Cart> lockByUserId(Long userId);
    }

    public interface Orders extends JpaRepository<Order, Long> {
        Page<Order> findByUserIdOrderByPlacedAtDesc(Long userId, Pageable pageable);

        @EntityGraph(attributePaths = "items")
        Optional<Order> findByOrderNumberAndUserId(String orderNumber, Long userId);

        @Query("""
                select count(i) > 0 from Order o join o.items i
                where o.userId = :userId and i.productId = :productId
                  and o.status <> com.nidaam.homesense.model.entity.Enums$OrderStatus.CANCELLED
                """)
        boolean hasPurchased(Long userId, String productId);

        @EntityGraph(attributePaths = "items")
        Optional<Order> findByOrderNumber(String orderNumber);

        List<Order> findTop10ByUserIdOrderByPlacedAtDesc(Long userId);
    }

    public interface Payments extends JpaRepository<Payment, Long> {
        Optional<Payment> findByOrderId(Long orderId);
    }

    public interface Wishlist extends JpaRepository<WishlistItem, WishlistItem.Key> {
        List<WishlistItem> findByUserIdOrderByAddedAtDesc(Long userId);

        boolean existsByUserIdAndProductId(Long userId, String productId);

        long countByUserId(Long userId);
    }

    public interface Settings extends JpaRepository<AppSetting, String> {
    }
}
