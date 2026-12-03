package com.whistlestop.service;

import com.whistlestop.entity.MenuItem;
import com.whistlestop.entity.MenuItemSizePrice;
import com.whistlestop.entity.Order;
import com.whistlestop.entity.OrderItem;
import com.whistlestop.entity.OrderStatus;
import com.whistlestop.entity.User;
import com.whistlestop.exception.InvalidOrderRequestException;
import com.whistlestop.exception.InvalidOrderStatusException;
import com.whistlestop.exception.MenuItemNotFoundException;
import com.whistlestop.exception.MenuItemUnavailableException;
import com.whistlestop.exception.OrderNotFoundException;
import com.whistlestop.repository.MenuItemRepository;
import com.whistlestop.repository.OrderRepository;
import com.whistlestop.repository.UserRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

/**
 * Places orders and moves them through their lifecycle.
 *
 * <p>Every status change in the app goes through {@link #updateOrderStatus}, whether it comes
 * from the order API, the staff dashboard or the auto-cancel job. That one method checks the
 * move against {@link OrderStatus}, archives finished orders and awards loyalty stamps, so the
 * rules cannot drift apart between callers.
 */
@Service
public class OrderService {

    /** Staff need this long to make an order, so a pickup time must be at least this far ahead. */
    static final int MINIMUM_NOTICE_MINUTES = 15;

    private final OrderRepository orderRepository;
    private final MenuItemRepository menuItemRepository;
    private final UserRepository userRepository;
    private final Clock clock;
    private final int loyaltyBuyCount;
    private final LocalTime openingTime;
    private final LocalTime closingTime;

    public OrderService(OrderRepository orderRepository,
                        MenuItemRepository menuItemRepository,
                        UserRepository userRepository,
                        Clock clock,
                        @Value("${loyalty.buy.count}") int loyaltyBuyCount,
                        @Value("${station.opening.hour}") int openingHour,
                        @Value("${station.closing.hour}") int closingHour) {
        this.orderRepository = orderRepository;
        this.menuItemRepository = menuItemRepository;
        this.userRepository = userRepository;
        this.clock = clock;
        this.loyaltyBuyCount = loyaltyBuyCount;
        this.openingTime = LocalTime.of(openingHour, 0);
        this.closingTime = LocalTime.of(closingHour, 0);
    }

    /**
     * Creates a NEW order from the basket. Line {@code i} is {@code quantities[i]} x
     * {@code menuItemIds[i]} in size {@code sizes[i]}. Prices come from the menu, never from
     * the request. The whole order is saved in one transaction, so a bad line saves nothing.
     *
     * @param customer   the logged-in customer, or null for a guest order
     * @param guestName  name to call out for a guest order; ignored for a customer
     * @param pickupTime optional collection time within opening hours, at least
     *                   {@value #MINIMUM_NOTICE_MINUTES} minutes from now
     */
    @Transactional
    public Order placeOrder(User customer, String guestName, List<Long> menuItemIds, List<String> sizes,
                            List<Integer> quantities, LocalTime pickupTime) {
        if (customer == null && (guestName == null || guestName.isBlank())) {
            throw new InvalidOrderRequestException("A guest order needs a guestName");
        }
        if (menuItemIds == null || sizes == null || quantities == null || menuItemIds.isEmpty()) {
            throw new InvalidOrderRequestException("An order needs at least one item");
        }
        if (menuItemIds.size() != sizes.size() || sizes.size() != quantities.size()) {
            throw new InvalidOrderRequestException("menuItemIds, sizes and quantities must have the same length");
        }
        if (pickupTime != null) {
            validatePickupTime(pickupTime);
        }

        Order order = new Order(customer, customer == null ? guestName.strip() : null,
                OrderStatus.NEW, BigDecimal.ZERO, false);
        if (pickupTime != null) {
            order.setPickupTime(pickupTime);
            order.setAdvanceOrder(true);
        }

        BigDecimal total = BigDecimal.ZERO;
        for (int i = 0; i < menuItemIds.size(); i++) {
            Long menuItemId = menuItemIds.get(i);
            MenuItem menuItem = menuItemRepository.findById(menuItemId)
                    .orElseThrow(() -> new MenuItemNotFoundException(menuItemId));
            if (!Boolean.TRUE.equals(menuItem.getIsAvailable())) {
                throw new MenuItemUnavailableException(menuItem.getName());
            }
            MenuItemSizePrice size = findSize(menuItem, sizes.get(i));
            Integer quantity = quantities.get(i);
            if (quantity == null || quantity < 1) {
                throw new InvalidOrderRequestException("Each quantity must be at least 1");
            }

            // The price is copied onto the line, so a later menu price change does not alter this order.
            order.getItems().add(new OrderItem(order, menuItem, size.getSize(), quantity, size.getPrice()));
            total = total.add(size.getPrice().multiply(BigDecimal.valueOf(quantity)));
        }
        order.setTotalPrice(total);
        return orderRepository.save(order);
    }

    /**
     * Moves an order to {@code newStatus} if the lifecycle allows it. Asking for the status the
     * order already has changes nothing, so a double click on the dashboard is harmless.
     *
     * @throws OrderNotFoundException      if there is no order with that id
     * @throws InvalidOrderStatusException if the move is not allowed, for example NEW to READY
     */
    @Transactional
    public Order updateOrderStatus(Long orderId, OrderStatus newStatus) {
        if (newStatus == null) {
            throw new InvalidOrderRequestException("A new status is required");
        }
        Order order = orderRepository.findById(orderId)
                .orElseThrow(() -> new OrderNotFoundException(orderId));

        OrderStatus current = order.getStatus();
        if (current == newStatus) {
            return order;
        }
        if (!current.canMoveTo(newStatus)) {
            throw new InvalidOrderStatusException(current, newStatus);
        }

        order.setStatus(newStatus);
        order.setLastStatusChange(LocalDateTime.now(clock));
        if (newStatus.isFinal()) {
            // Collected and cancelled orders leave the live dashboard for the archive.
            order.setArchived(true);
        }
        if (newStatus == OrderStatus.COLLECTED) {
            awardLoyaltyStamp(order);
        }
        return orderRepository.save(order);
    }

    public List<Order> getOrdersForCustomer(User customer) {
        return orderRepository.findByCustomer(customer);
    }

    /** Orders staff still have to deal with: NEW, ACCEPTED, PREPARING and READY. */
    public List<Order> getActiveOrders() {
        return orderRepository.findByStatusIn(OrderStatus.ACTIVE);
    }

    public Order getOrderById(Long orderId) {
        return orderRepository.findById(orderId).orElseThrow(() -> new OrderNotFoundException(orderId));
    }

    private void validatePickupTime(LocalTime pickupTime) {
        if (pickupTime.isBefore(openingTime) || pickupTime.isAfter(closingTime)) {
            throw new InvalidOrderRequestException(
                    "Pickup time must be between " + openingTime + " and " + closingTime);
        }
        LocalTime now = LocalTime.now(clock).withSecond(0).withNano(0);
        LocalTime earliest = now.plusMinutes(MINIMUM_NOTICE_MINUTES);
        // LocalTime wraps at midnight: 23:50 plus 15 minutes is 00:05, which would make every
        // time later today look acceptable. Late at night no pickup is possible today.
        if (earliest.isBefore(now)) {
            throw new InvalidOrderRequestException("No pickup times are left today");
        }
        if (pickupTime.isBefore(earliest)) {
            throw new InvalidOrderRequestException("Pickup time must be at least " + MINIMUM_NOTICE_MINUTES
                    + " minutes from now (earliest: " + earliest + ")");
        }
    }

    /** The menu item's price for the requested size, matched ignoring case. */
    private static MenuItemSizePrice findSize(MenuItem menuItem, String requestedSize) {
        return menuItem.getSizePrices().stream()
                .filter(size -> size.getSize().equalsIgnoreCase(requestedSize == null ? "" : requestedSize.strip()))
                .findFirst()
                .orElseThrow(() -> new InvalidOrderRequestException(menuItem.getName() + " is not sold in size '"
                        + requestedSize + "'. Sizes: " + menuItem.getSizePrices().stream()
                        .map(MenuItemSizePrice::getSize).toList()));
    }

    /** One stamp per collected order; every {@code loyaltyBuyCount}-th stamp completes a card and the count restarts. */
    private void awardLoyaltyStamp(Order order) {
        User customer = order.getCustomer();
        if (customer == null) {
            return; // guests do not collect stamps
        }
        customer.setTotalCompletedOrders(customer.getTotalCompletedOrders() + 1);
        int stamps = customer.getLoyaltyCount() + 1;
        customer.setLoyaltyCount(stamps >= loyaltyBuyCount ? 0 : stamps);
        userRepository.save(customer);
    }
}
