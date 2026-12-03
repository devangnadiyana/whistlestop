package com.whistlestop;

import com.jayway.jsonpath.JsonPath;
import com.whistlestop.entity.User;
import com.whistlestop.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.is;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Starts the whole application against an in-memory H2 database (in MySQL mode), with the
 * real security filters, and drives orders through the HTTP API the way the two frontends do:
 * the customer app places and polls orders, the staff dashboard moves them along.
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:whistlestop;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop"
})
@AutoConfigureMockMvc
class OrderFlowIntegrationTest {

    @Autowired MockMvc mockMvc;
    @Autowired UserRepository userRepository;

    /** A drink from the menu the app seeds on start-up. */
    private record Drink(long id, String name, String size) {
    }

    private Drink firstDrinkOnTheMenu() throws Exception {
        String menu = mockMvc.perform(get("/api/menu"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        Number id = JsonPath.read(menu, "$[0].itemId");
        String name = JsonPath.read(menu, "$[0].name");
        String size = JsonPath.read(menu, "$[0].sizePrices[0].size");
        return new Drink(id.longValue(), name, size);
    }

    /** Registers a customer and returns their JWT. */
    private String registerCustomer(String email) throws Exception {
        String response = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"firstname": "Ada", "lastname": "Lovelace", "email": "%s",
                                 "password": "secret123", "role": "CUSTOMER"}
                                """.formatted(email)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(response, "$.token");
    }

    /** Places an order for one drink: as the customer with {@code token}, or as a guest if it is null. */
    private long placeOrder(String token, Drink drink, int quantity) throws Exception {
        MockHttpServletRequestBuilder request = post("/api/orders/order")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"guestName": %s, "menuItemIds": [%d], "sizes": ["%s"], "quantities": [%d]}
                        """.formatted(token == null ? "\"Grace\"" : "null", drink.id(), drink.size(), quantity));
        if (token != null) {
            request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
        }
        String response = mockMvc.perform(request)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status", is("NEW")))
                .andReturn().getResponse().getContentAsString();
        Number id = JsonPath.read(response, "$.id");
        return id.longValue();
    }

    /** Clicks a status button on the staff dashboard. */
    private void staffMovesOrder(long orderId, String newStatus) throws Exception {
        mockMvc.perform(patch("/api/staff/orders/{id}/status", orderId).param("status", newStatus))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is(newStatus)));
    }

    @Test
    void customerOrderGoesThroughEveryStageAndEarnsALoyaltyStamp() throws Exception {
        String token = registerCustomer("ada@test.com");
        Drink drink = firstDrinkOnTheMenu();

        long orderId = placeOrder(token, drink, 2);
        for (String status : List.of("ACCEPTED", "PREPARING", "READY", "COLLECTED")) {
            staffMovesOrder(orderId, status);
        }

        // What the customer's progress page sees, including the drink loaded lazily for each line.
        mockMvc.perform(get("/api/orders/{id}", orderId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("COLLECTED")))
                .andExpect(jsonPath("$.archived", is(true)))
                .andExpect(jsonPath("$.items[0].menuItem.name", is(drink.name())))
                .andExpect(jsonPath("$.items[0].quantity", is(2)));

        // The stamp is awarded although the change came from the staff dashboard, not the order API.
        User ada = userRepository.findByEmail("ada@test.com").orElseThrow();
        assertThat(ada.getLoyaltyCount()).isEqualTo(1);
        assertThat(ada.getTotalCompletedOrders()).isEqualTo(1);

        mockMvc.perform(get("/api/orders/mine").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].id", hasItem((int) orderId)));
    }

    @Test
    void orderCannotSkipAStageAndAFinishedOrderIsFinal() throws Exception {
        long orderId = placeOrder(null, firstDrinkOnTheMenu(), 1);

        mockMvc.perform(patch("/api/staff/orders/{id}/status", orderId).param("status", "READY"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message", containsString("Cannot change status from NEW to READY")));

        staffMovesOrder(orderId, "CANCELLED");

        mockMvc.perform(put("/api/orders/{id}/status", orderId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"newStatus\": \"ACCEPTED\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message", containsString("already CANCELLED")));
    }

    @Test
    void badOrdersAreRejectedWithAReason() throws Exception {
        Drink drink = firstDrinkOnTheMenu();

        mockMvc.perform(post("/api/orders/order").contentType(MediaType.APPLICATION_JSON).content("""
                        {"guestName": "Grace", "menuItemIds": [%d], "sizes": ["Gigantic"], "quantities": [1]}
                        """.formatted(drink.id())))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", containsString("not sold in size 'Gigantic'")));

        mockMvc.perform(post("/api/orders/order").contentType(MediaType.APPLICATION_JSON).content("""
                        {"guestName": "Grace", "menuItemIds": [9999], "sizes": ["Regular"], "quantities": [1]}
                        """))
                .andExpect(status().isNotFound());

        mockMvc.perform(post("/api/orders/order").contentType(MediaType.APPLICATION_JSON).content("""
                        {"menuItemIds": [%d], "sizes": ["%s"], "quantities": [1]}
                        """.formatted(drink.id(), drink.size())))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", containsString("guestName")));

        mockMvc.perform(get("/api/orders/mine")).andExpect(status().isUnauthorized());
    }
}
