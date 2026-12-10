package com.nidaam.homesense.web;

import com.nidaam.homesense.config.SecurityConfig;
import com.nidaam.homesense.model.entity.Enums;
import com.nidaam.homesense.model.entity.User;
import com.nidaam.homesense.security.JwtAuthenticationFilter;
import com.nidaam.homesense.security.JwtService;
import com.nidaam.homesense.service.AccountService;
import com.nidaam.homesense.service.AuthService;
import com.nidaam.homesense.service.CartService;
import com.nidaam.homesense.service.CatalogService;
import com.nidaam.homesense.service.CheckoutService;
import com.nidaam.homesense.service.ChurnQueryService;
import com.nidaam.homesense.service.ChurnScoringService;
import com.nidaam.homesense.service.ClickstreamService;
import com.nidaam.homesense.service.CustomerAdminService;
import com.nidaam.homesense.service.DashboardService;
import com.nidaam.homesense.service.InventoryService;
import com.nidaam.homesense.service.PhotoLibrary;
import com.nidaam.homesense.service.ModelHealthService;
import com.nidaam.homesense.service.OrderAdminService;
import com.nidaam.homesense.service.OrderService;
import com.nidaam.homesense.service.RecentlyViewed;
import com.nidaam.homesense.service.RecommendationService;
import com.nidaam.homesense.service.RetentionService;
import com.nidaam.homesense.service.ReviewService;
import com.nidaam.homesense.service.WishlistService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Role rules for every area of the API, checked with real signed tokens. */
@WebMvcTest
@Import({SecurityConfig.class, JwtService.class, JwtAuthenticationFilter.class})
@TestPropertySource(properties = {"homesense.jwt.secret=test-secret-that-is-long-enough-for-hs256", "homesense.jwt.lifetime=1h"})
class ApiSecurityTest {

    @Autowired private MockMvc mvc;
    @Autowired private JwtService jwt;

    @MockitoBean private AuthService auth;
    @MockitoBean private AccountService accounts;
    @MockitoBean private CartService carts;
    @MockitoBean private CatalogService catalog;
    @MockitoBean private CheckoutService checkout;
    @MockitoBean private ChurnQueryService churnQueries;
    @MockitoBean private ChurnScoringService scoring;
    @MockitoBean private ClickstreamService clickstream;
    @MockitoBean private CustomerAdminService customers;
    @MockitoBean private DashboardService dashboard;
    @MockitoBean private InventoryService inventory;
    @MockitoBean private ModelHealthService models;
    @MockitoBean private OrderAdminService orderAdmin;
    @MockitoBean private OrderService orders;
    @MockitoBean private PhotoLibrary photos;
    @MockitoBean private RecentlyViewed recentlyViewed;
    @MockitoBean private RecommendationService recommendations;
    @MockitoBean private RetentionService retention;
    @MockitoBean private ReviewService reviews;
    @MockitoBean private WishlistService wishlist;

    private String token(Enums.Role role) {
        User user = new User();
        user.setEmail(role.name().toLowerCase() + "@nidaam.example");
        user.setFullName("Test User");
        user.setRole(role);
        user.setCreatedAt(Instant.now());
        ReflectionTestUtils.setField(user, "id", 42L);
        return jwt.issue(user);
    }

    private MockHttpServletRequestBuilder as(Enums.Role role, MockHttpServletRequestBuilder request) {
        return request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token(role));
    }

    @Test
    void guestsAreAskedToSignInForAdminAndCustomerAreas() throws Exception {
        for (String path : List.of("/api/admin/dashboard", "/api/cart", "/api/checkout", "/api/orders", "/api/account", "/api/wishlist")) {
            mvc.perform(get(path)).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.message").value("Sign in to continue."));
        }
    }

    @Test
    void customerCannotReachAnyAdminEndpoint() throws Exception {
        for (String path : List.of("/api/admin/dashboard", "/api/admin/churn", "/api/admin/products", "/api/admin/models",
                "/api/admin/orders", "/api/admin/customers")) {
            mvc.perform(as(Enums.Role.CUSTOMER, get(path))).andExpect(status().isForbidden());
        }
    }

    @Test
    void customerCannotTriggerAdminActions() throws Exception {
        mvc.perform(as(Enums.Role.CUSTOMER, post("/api/admin/churn/score"))).andExpect(status().isForbidden());
        mvc.perform(as(Enums.Role.CUSTOMER, post("/api/admin/models/retrain"))).andExpect(status().isForbidden());
    }

    @Test
    void adminCanOpenInventory() throws Exception {
        when(inventory.list(any(), any(), anyBoolean(), anyInt())).thenReturn(Page.empty());
        mvc.perform(as(Enums.Role.ADMIN, get("/api/admin/products"))).andExpect(status().isOk());
    }

    @Test
    void adminIsNotACustomer() throws Exception {
        mvc.perform(as(Enums.Role.ADMIN, get("/api/cart"))).andExpect(status().isForbidden());
    }

    @Test
    void tamperedTokenIsTreatedAsAGuest() throws Exception {
        String forged = token(Enums.Role.CUSTOMER).replaceFirst(".$", "x");
        mvc.perform(get("/api/cart").header(HttpHeaders.AUTHORIZATION, "Bearer " + forged)).andExpect(status().isUnauthorized());
    }

    @Test
    void expiredTokenIsRejected() throws Exception {
        JwtService shortLived = new JwtService("test-secret-that-is-long-enough-for-hs256", Duration.ofSeconds(-5));
        User user = new User();
        user.setEmail("old@nidaam.example");
        user.setFullName("Old Token");
        user.setRole(Enums.Role.CUSTOMER);
        ReflectionTestUtils.setField(user, "id", 9L);
        mvc.perform(get("/api/cart").header(HttpHeaders.AUTHORIZATION, "Bearer " + shortLived.issue(user))).andExpect(status().isUnauthorized());
    }

    @Test
    void catalogueIsOpenToGuests() throws Exception {
        when(catalog.categories()).thenReturn(List.of());
        mvc.perform(get("/api/catalog/categories")).andExpect(status().isOk());
    }

    @Test
    void guestsCannotPostReviews() throws Exception {
        mvc.perform(post("/api/catalog/products/NH-SOF-1001/reviews").contentType("application/json").content("{}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void unknownRoutesAreDeniedByDefault() throws Exception {
        mvc.perform(as(Enums.Role.CUSTOMER, get("/api/internal/anything"))).andExpect(status().isForbidden());
        mvc.perform(get("/actuator/env")).andExpect(status().isUnauthorized());
    }
}
