package com.whistlestop.controller;

import com.whistlestop.config.JWTAuthenticationFilter;
import com.whistlestop.config.SecurityConfiguration;
import com.whistlestop.entity.Order;
import com.whistlestop.entity.OrderStatus;
import com.whistlestop.entity.Role;
import com.whistlestop.entity.User;
import com.whistlestop.exception.InvalidOrderRequestException;
import com.whistlestop.exception.InvalidOrderStatusException;
import com.whistlestop.exception.MenuItemNotFoundException;
import com.whistlestop.exception.MenuItemUnavailableException;
import com.whistlestop.exception.OrderNotFoundException;
import com.whistlestop.service.OrderService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.security.autoconfigure.SecurityAutoConfiguration;
import org.springframework.boot.security.autoconfigure.web.servlet.ServletWebSecurityAutoConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.math.BigDecimal;
import java.time.LocalTime;
import java.util.List;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.ArgumentMatchers.same;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The HTTP layer of the order API: request validation, status codes and JSON error bodies. */
@WebMvcTest(
        controllers = OrderController.class,
        excludeAutoConfiguration = {SecurityAutoConfiguration.class, ServletWebSecurityAutoConfiguration.class},
        excludeFilters = @ComponentScan.Filter(
                type = FilterType.ASSIGNABLE_TYPE,
                classes = {SecurityConfiguration.class, JWTAuthenticationFilter.class}
        )
)
class OrderControllerTest {

    private static final String GUEST_ORDER = """
            {"guestName": "Alice", "menuItemIds": [1], "sizes": ["Regular"], "quantities": [2]}
            """;

    @Autowired MockMvc mockMvc;
    @MockitoBean OrderService orderService;

    @AfterEach
    void logOut() {
        SecurityContextHolder.clearContext();
    }

    private static Order order(long id, OrderStatus status) {
        Order order = new Order(null, "Alice", status, new BigDecimal("5.00"), false);
        order.setId(id);
        return order;
    }

    private static User logInAsCustomer() {
        User alice = User.builder().email("alice@test.com").name("Alice").role(Role.CUSTOMER).build();
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(alice, null, alice.getAuthorities()));
        return alice;
    }

    private ResultActions postOrder(String json) throws Exception {
        return mockMvc.perform(post("/api/orders/order").contentType(MediaType.APPLICATION_JSON).content(json));
    }

    private ResultActions putStatus(long orderId, String json) throws Exception {
        return mockMvc.perform(put("/api/orders/" + orderId + "/status")
                .contentType(MediaType.APPLICATION_JSON).content(json));
    }

    // ── POST /api/orders/order ───────────────────────────────────────────────

    @Test
    void guestOrderIsCreatedWithItsLocation() throws Exception {
        when(orderService.placeOrder(isNull(), eq("Alice"), eq(List.of(1L)), eq(List.of("Regular")), eq(List.of(2)), isNull()))
                .thenReturn(order(5, OrderStatus.NEW));

        postOrder(GUEST_ORDER)
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "/api/orders/5"))
                .andExpect(jsonPath("$.id", is(5)))
                .andExpect(jsonPath("$.status", is("NEW")));
    }

    @Test
    void loggedInCustomerIsTakenFromTheTokenNotTheBody() throws Exception {
        User alice = logInAsCustomer();
        when(orderService.placeOrder(same(alice), any(), any(), any(), any(), any())).thenReturn(order(6, OrderStatus.NEW));

        postOrder("""
                {"customerId": 999, "menuItemIds": [1], "sizes": ["Large"], "quantities": [1]}
                """)
                .andExpect(status().isCreated());

        verify(orderService).placeOrder(same(alice), isNull(), eq(List.of(1L)), eq(List.of("Large")), eq(List.of(1)), isNull());
    }

    @Test
    void pickupTimeIsReadAsATimeOfDay() throws Exception {
        when(orderService.placeOrder(any(), any(), any(), any(), any(), eq(LocalTime.of(14, 30))))
                .thenReturn(order(7, OrderStatus.NEW));

        postOrder("""
                {"guestName": "Alice", "menuItemIds": [1], "sizes": ["Regular"], "quantities": [1], "pickupTime": "14:30"}
                """)
                .andExpect(status().isCreated());
    }

    @Test
    void listsOfDifferentLengthsAreRejectedBeforeReachingTheService() throws Exception {
        postOrder("""
                {"guestName": "Alice", "menuItemIds": [1, 2], "sizes": ["Regular"], "quantities": [1, 1]}
                """)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", containsString("same length")));

        verifyNoInteractions(orderService);
    }

    @Test
    void emptyBasketIsRejected() throws Exception {
        postOrder("""
                {"guestName": "Alice", "menuItemIds": [], "sizes": [], "quantities": []}
                """)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", containsString("menuItemIds")));

        verifyNoInteractions(orderService);
    }

    @Test
    void quantityOfZeroIsRejected() throws Exception {
        postOrder("""
                {"guestName": "Alice", "menuItemIds": [1], "sizes": ["Regular"], "quantities": [0]}
                """)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", containsString("quantities")));

        verifyNoInteractions(orderService);
    }

    @Test
    void malformedJsonIsRejected() throws Exception {
        postOrder("{\"menuItemIds\": [1,")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status", is(400)));
    }

    @Test
    void unknownMenuItemIs404() throws Exception {
        when(orderService.placeOrder(any(), any(), any(), any(), any(), any()))
                .thenThrow(new MenuItemNotFoundException(1L));

        postOrder(GUEST_ORDER)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message", containsString("1")));
    }

    @Test
    void unavailableDrinkIs409() throws Exception {
        when(orderService.placeOrder(any(), any(), any(), any(), any(), any()))
                .thenThrow(new MenuItemUnavailableException("Latte"));

        postOrder(GUEST_ORDER)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message", is("Latte is not available right now")));
    }

    @Test
    void ruleBrokenInTheServiceIs400WithItsMessage() throws Exception {
        when(orderService.placeOrder(any(), any(), any(), any(), any(), any()))
                .thenThrow(new InvalidOrderRequestException("Pickup time must be between 05:00 and 23:00"));

        postOrder(GUEST_ORDER)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", is("Pickup time must be between 05:00 and 23:00")));
    }

    // ── GET /api/orders/mine ─────────────────────────────────────────────────

    @Test
    void orderHistoryNeedsALogin() throws Exception {
        mockMvc.perform(get("/api/orders/mine")).andExpect(status().isUnauthorized());

        verifyNoInteractions(orderService);
    }

    @Test
    void loggedInCustomerSeesTheirOrders() throws Exception {
        User alice = logInAsCustomer();
        when(orderService.getOrdersForCustomer(alice))
                .thenReturn(List.of(order(1, OrderStatus.COLLECTED), order(2, OrderStatus.NEW)));

        mockMvc.perform(get("/api/orders/mine"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)));
    }

    // ── GET /api/orders/staff/active and /api/orders/{id} ────────────────────

    @Test
    void activeOrdersAreListed() throws Exception {
        when(orderService.getActiveOrders()).thenReturn(List.of(order(1, OrderStatus.NEW), order(2, OrderStatus.READY)));

        mockMvc.perform(get("/api/orders/staff/active"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[1].status", is("READY")));
    }

    @Test
    void orderIsReturnedById() throws Exception {
        when(orderService.getOrderById(1L)).thenReturn(order(1, OrderStatus.PREPARING));

        mockMvc.perform(get("/api/orders/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("PREPARING")));
    }

    @Test
    void unknownOrderIs404WithAJsonBody() throws Exception {
        when(orderService.getOrderById(99L)).thenThrow(new OrderNotFoundException(99L));

        mockMvc.perform(get("/api/orders/99"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status", is(404)))
                .andExpect(jsonPath("$.message", is("No order found with id: 99")));
    }

    // ── PUT /api/orders/{id}/status ──────────────────────────────────────────

    @Test
    void allowedStatusChangeReturnsTheUpdatedOrder() throws Exception {
        when(orderService.updateOrderStatus(1L, OrderStatus.ACCEPTED)).thenReturn(order(1, OrderStatus.ACCEPTED));

        putStatus(1, "{\"newStatus\": \"ACCEPTED\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("ACCEPTED")));
    }

    @Test
    void statusChangeTheLifecycleForbidsIs409() throws Exception {
        when(orderService.updateOrderStatus(1L, OrderStatus.COLLECTED))
                .thenThrow(new InvalidOrderStatusException(OrderStatus.NEW, OrderStatus.COLLECTED));

        putStatus(1, "{\"newStatus\": \"COLLECTED\"}")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message", containsString("Cannot change status from NEW to COLLECTED")));
    }

    @Test
    void missingStatusIs400() throws Exception {
        putStatus(1, "{}").andExpect(status().isBadRequest());

        verifyNoInteractions(orderService);
    }

    @Test
    void statusThatDoesNotExistIs400() throws Exception {
        putStatus(1, "{\"newStatus\": \"BREWING\"}").andExpect(status().isBadRequest());

        verifyNoInteractions(orderService);
    }

    @Test
    void statusChangeForAnUnknownOrderIs404() throws Exception {
        when(orderService.updateOrderStatus(99L, OrderStatus.ACCEPTED)).thenThrow(new OrderNotFoundException(99L));

        putStatus(99, "{\"newStatus\": \"ACCEPTED\"}").andExpect(status().isNotFound());
    }
}
