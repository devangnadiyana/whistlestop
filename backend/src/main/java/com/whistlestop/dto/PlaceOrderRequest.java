package com.whistlestop.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalTime;
import java.util.List;

/**
 * Body of {@code POST /api/orders/order}. The three lists describe the basket line by line:
 * line {@code i} is {@code quantities[i]} x {@code menuItemIds[i]} in size {@code sizes[i]}.
 *
 * <p>There is no customer id in the body. A logged-in customer is identified from their JWT,
 * so nobody can place orders (or collect loyalty points) as somebody else. Without a token
 * the order is a guest order and needs a {@code guestName}.
 */
public class PlaceOrderRequest {

    /** Upper limit on one basket line, which keeps totals well inside the price column. */
    public static final int MAX_QUANTITY_PER_LINE = 50;

    @Size(max = 100)
    private String guestName;

    @NotEmpty(message = "must contain at least one item")
    private List<@NotNull Long> menuItemIds;

    @NotEmpty(message = "must contain a size for each item")
    private List<@NotBlank String> sizes;

    @NotEmpty(message = "must contain a quantity for each item")
    private List<@NotNull @Min(1) @Max(MAX_QUANTITY_PER_LINE) Integer> quantities;

    /** Optional collection time, for example "14:30". Checked against opening hours by the service. */
    private LocalTime pickupTime;

    @JsonIgnore
    @AssertTrue(message = "menuItemIds, sizes and quantities must have the same length")
    public boolean isEveryLineComplete() {
        if (menuItemIds == null || sizes == null || quantities == null) {
            return true; // a missing list is already reported by @NotEmpty
        }
        return menuItemIds.size() == sizes.size() && sizes.size() == quantities.size();
    }

    public String getGuestName() {
        return guestName;
    }

    public void setGuestName(String guestName) {
        this.guestName = guestName;
    }

    public List<Long> getMenuItemIds() {
        return menuItemIds;
    }

    public void setMenuItemIds(List<Long> menuItemIds) {
        this.menuItemIds = menuItemIds;
    }

    public List<String> getSizes() {
        return sizes;
    }

    public void setSizes(List<String> sizes) {
        this.sizes = sizes;
    }

    public List<Integer> getQuantities() {
        return quantities;
    }

    public void setQuantities(List<Integer> quantities) {
        this.quantities = quantities;
    }

    public LocalTime getPickupTime() {
        return pickupTime;
    }

    public void setPickupTime(LocalTime pickupTime) {
        this.pickupTime = pickupTime;
    }
}
