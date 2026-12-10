package com.nidaam.homesense.service;

import com.nidaam.homesense.dto.Api;
import com.nidaam.homesense.model.entity.Order;
import com.nidaam.homesense.repository.CustomerRepositories;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.NoSuchElementException;

/** A customer's own order history. */
@Service
public class OrderService {

    private static final int PAGE_SIZE = 10;

    private final CustomerRepositories.Orders orders;
    private final CustomerRepositories.Payments payments;

    public OrderService(CustomerRepositories.Orders orders, CustomerRepositories.Payments payments) {
        this.orders = orders;
        this.payments = payments;
    }

    @Transactional(readOnly = true)
    public Api.PageOf<Api.OrderSummary> history(Long userId, int page) {
        return Api.PageOf.of(orders.findByUserIdOrderByPlacedAtDesc(userId, PageRequest.of(Math.max(page, 0), PAGE_SIZE)), Api.OrderSummary::of);
    }

    @Transactional(readOnly = true)
    public Api.OrderView detail(Long userId, String orderNumber) {
        Order order = orders.findByOrderNumberAndUserId(orderNumber, userId).orElseThrow(NoSuchElementException::new);
        return Api.OrderView.of(order, payments.findByOrderId(order.getId()).orElse(null));
    }
}
