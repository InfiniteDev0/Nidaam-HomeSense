package com.nidaam.homesense.web.admin;

import com.nidaam.homesense.dto.Api;
import com.nidaam.homesense.model.entity.Enums;
import com.nidaam.homesense.service.CustomerAdminService;
import com.nidaam.homesense.service.OrderAdminService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Orders and the customers behind them. */
@RestController
@RequestMapping("/api/admin")
public class AdminPeopleController {

    private final OrderAdminService orders;
    private final CustomerAdminService customers;

    public AdminPeopleController(OrderAdminService orders, CustomerAdminService customers) {
        this.orders = orders;
        this.customers = customers;
    }

    @GetMapping("/orders")
    public Api.AdminOrders orders(@RequestParam(required = false) Enums.OrderStatus status, @RequestParam(required = false) String search,
                                  @RequestParam(defaultValue = "0") int page) {
        return orders.search(status, search, page);
    }

    @GetMapping("/orders/{number}")
    public Api.AdminOrder order(@PathVariable String number) {
        return orders.detail(number);
    }

    @PatchMapping("/orders/{number}")
    public Api.AdminOrder changeStatus(@PathVariable String number, @RequestBody Api.StatusChange change) {
        return orders.changeStatus(number, change.status());
    }

    @GetMapping("/customers")
    public Api.PageOf<Api.AdminCustomerRow> customers(@RequestParam(required = false) String search,
                                                      @RequestParam(required = false) Enums.RiskLevel risk,
                                                      @RequestParam(required = false) CustomerAdminService.Sort sort,
                                                      @RequestParam(defaultValue = "0") int page) {
        return customers.search(search, risk, sort, page);
    }

    @GetMapping("/customers/{id}")
    public Api.AdminCustomer customer(@PathVariable Long id) {
        return customers.detail(id);
    }
}
