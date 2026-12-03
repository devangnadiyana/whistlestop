package com.whistlestop.entity;

import com.fasterxml.jackson.annotation.JsonBackReference;
import com.fasterxml.jackson.annotation.JsonManagedReference;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

/**
 * A customer's order: who it is for, its lines, its total and where it is in the lifecycle
 * described by {@link OrderStatus}.
 */
@Entity
@Table(name = "orders")
public class Order {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** The customer's account, or null for a guest order. Loaded only when needed. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "customer_id")
    @JsonBackReference("user-orders")
    private User customer;

    /** Name to call out when a guest order is ready. */
    @Column(length = 100)
    private String guestName;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private OrderStatus status;

    /** Exact money: up to 999,999.99, never a floating point number. */
    @Column(nullable = false, precision = 8, scale = 2)
    private BigDecimal totalPrice;

    @Column(nullable = false, updatable = false)
    private LocalDateTime orderTime;

    /** Requested collection time, or null for "as soon as possible". */
    @Column
    private LocalTime pickupTime;

    /** True when the customer chose a pickup time in advance. */
    @Column(nullable = false)
    private boolean advanceOrder = false;

    @Column(nullable = false)
    private boolean loyaltyRedeemed = false;

    /** True once the order is COLLECTED or CANCELLED and has moved to the archive view. */
    @Column(nullable = false)
    private boolean archived = false;

    /** When the status last changed; the auto-cancel job uses it to find stalled orders. */
    @Column(nullable = false)
    private LocalDateTime lastStatusChange;

    /** The order's lines. They are saved and deleted with the order. */
    @OneToMany(mappedBy = "order", cascade = CascadeType.ALL, orphanRemoval = true)
    @JsonManagedReference
    private List<OrderItem> items = new ArrayList<>();

    public Order() {
    }

    public Order(User customer, String guestName, OrderStatus status, BigDecimal totalPrice, boolean loyaltyRedeemed) {
        this.customer = customer;
        this.guestName = guestName;
        this.status = status;
        this.totalPrice = totalPrice;
        this.loyaltyRedeemed = loyaltyRedeemed;
    }

    /** Stamps the order time and starts every order as NEW unless a status was set. */
    @PrePersist
    protected void onCreate() {
        orderTime = LocalDateTime.now();
        lastStatusChange = orderTime;
        if (status == null) {
            status = OrderStatus.NEW;
        }
    }

    /** Total number of drinks across all lines. */
    public int getItemCount() {
        return items.stream().mapToInt(OrderItem::getQuantity).sum();
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public User getCustomer() {
        return customer;
    }

    public void setCustomer(User customer) {
        this.customer = customer;
    }

    public String getGuestName() {
        return guestName;
    }

    public void setGuestName(String guestName) {
        this.guestName = guestName;
    }

    public OrderStatus getStatus() {
        return status;
    }

    public void setStatus(OrderStatus status) {
        this.status = status;
    }

    public BigDecimal getTotalPrice() {
        return totalPrice;
    }

    public void setTotalPrice(BigDecimal totalPrice) {
        this.totalPrice = totalPrice;
    }

    public LocalDateTime getOrderTime() {
        return orderTime;
    }

    public void setOrderTime(LocalDateTime orderTime) {
        this.orderTime = orderTime;
    }

    public LocalTime getPickupTime() {
        return pickupTime;
    }

    public void setPickupTime(LocalTime pickupTime) {
        this.pickupTime = pickupTime;
    }

    public boolean isAdvanceOrder() {
        return advanceOrder;
    }

    public void setAdvanceOrder(boolean advanceOrder) {
        this.advanceOrder = advanceOrder;
    }

    public boolean isLoyaltyRedeemed() {
        return loyaltyRedeemed;
    }

    public void setLoyaltyRedeemed(boolean loyaltyRedeemed) {
        this.loyaltyRedeemed = loyaltyRedeemed;
    }

    public boolean isArchived() {
        return archived;
    }

    public void setArchived(boolean archived) {
        this.archived = archived;
    }

    public LocalDateTime getLastStatusChange() {
        return lastStatusChange;
    }

    public void setLastStatusChange(LocalDateTime lastStatusChange) {
        this.lastStatusChange = lastStatusChange;
    }

    public List<OrderItem> getItems() {
        return items;
    }

    public void setItems(List<OrderItem> items) {
        this.items = items;
    }
}
