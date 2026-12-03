package com.whistlestop.service;

import com.whistlestop.entity.MenuItem;
import com.whistlestop.entity.MenuItemSizePrice;
import com.whistlestop.entity.Order;
import com.whistlestop.entity.OrderItem;
import com.whistlestop.entity.OrderStatus;
import com.whistlestop.entity.Role;
import com.whistlestop.entity.User;
import com.whistlestop.exception.InvalidOrderRequestException;
import com.whistlestop.exception.InvalidOrderStatusException;
import com.whistlestop.exception.MenuItemNotFoundException;
import com.whistlestop.exception.MenuItemUnavailableException;
import com.whistlestop.exception.OrderNotFoundException;
import com.whistlestop.repository.MenuItemRepository;
import com.whistlestop.repository.OrderRepository;
import com.whistlestop.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OrderServiceTest {

    private static final ZoneId UK = ZoneId.of("Europe/London");
    private static final LocalDate TODAY = LocalDate.of(2026, 5, 1);
    private static final int LOYALTY_BUY_COUNT = 9;

    @Mock OrderRepository orderRepository;
    @Mock MenuItemRepository menuItemRepository;
    @Mock UserRepository userRepository;

    private OrderService orderService;

    @BeforeEach
    void setUp() {
        orderService = serviceAt(LocalTime.of(10, 0));
    }

    /** An OrderService whose clock reads {@code timeOfDay} today. Opening hours are 05:00 to 23:00. */
    private OrderService serviceAt(LocalTime timeOfDay) {
        Clock clock = Clock.fixed(TODAY.atTime(timeOfDay).atZone(UK).toInstant(), UK);
        return new OrderService(orderRepository, menuItemRepository, userRepository, clock, LOYALTY_BUY_COUNT, 5, 23);
    }

    private static MenuItem drink(String name, boolean available) {
        MenuItem item = new MenuItem(name, "desc", "url", BigDecimal.ONE, available, "Coffee", 10);
        item.getSizePrices().add(new MenuItemSizePrice(item, "Regular", new BigDecimal("2.50")));
        item.getSizePrices().add(new MenuItemSizePrice(item, "Large", new BigDecimal("3.00")));
        return item;
    }

    private void onMenu(long id, MenuItem item) {
        when(menuItemRepository.findById(id)).thenReturn(Optional.of(item));
    }

    private void saveReturnsTheOrder() {
        when(orderRepository.save(any(Order.class))).thenAnswer(invocation -> invocation.getArgument(0));
    }

    private static User customer(int loyaltyCount) {
        User user = User.builder().email("alice@test.com").name("Alice").role(Role.CUSTOMER).build();
        user.setLoyaltyCount(loyaltyCount);
        return user;
    }

    private static Order order(User customer, OrderStatus status) {
        Order order = new Order(customer, customer == null ? "Guest" : null, status, BigDecimal.TEN, false);
        order.setId(1L);
        order.setLastStatusChange(TODAY.atTime(9, 0));
        return order;
    }

    private void stored(Order order) {
        when(orderRepository.findById(1L)).thenReturn(Optional.of(order));
    }

    @Nested
    class PlacingAnOrder {

        @Test
        void totalIsTheSumOfMenuPricesTimesQuantities() {
            onMenu(1L, drink("Latte", true));
            onMenu(2L, drink("Mocha", true));
            saveReturnsTheOrder();

            Order order = orderService.placeOrder(null, "Bob", List.of(1L, 2L), List.of("Regular", "Large"),
                    List.of(2, 1), null);

            assertThat(order.getTotalPrice()).isEqualByComparingTo("8.00");
            assertThat(order.getStatus()).isEqualTo(OrderStatus.NEW);
            assertThat(order.getItemCount()).isEqualTo(3);
            assertThat(order.getItems()).extracting(OrderItem::getSize).containsExactly("Regular", "Large");
            assertThat(order.getItems()).extracting(OrderItem::getUnitPrice)
                    .containsExactly(new BigDecimal("2.50"), new BigDecimal("3.00"));
        }

        @Test
        void guestOrderKeepsTheGuestName() {
            onMenu(1L, drink("Latte", true));
            saveReturnsTheOrder();

            Order order = orderService.placeOrder(null, "  Bob ", List.of(1L), List.of("Regular"), List.of(1), null);

            assertThat(order.getCustomer()).isNull();
            assertThat(order.getGuestName()).isEqualTo("Bob");
        }

        @Test
        void customerOrderIsLinkedToTheirAccount() {
            User alice = customer(0);
            onMenu(1L, drink("Latte", true));
            saveReturnsTheOrder();

            Order order = orderService.placeOrder(alice, null, List.of(1L), List.of("Regular"), List.of(1), null);

            assertThat(order.getCustomer()).isSameAs(alice);
            assertThat(order.getGuestName()).isNull();
        }

        @Test
        void sizeIsMatchedIgnoringCase() {
            onMenu(1L, drink("Latte", true));
            saveReturnsTheOrder();

            Order order = orderService.placeOrder(null, "Bob", List.of(1L), List.of("LARGE"), List.of(1), null);

            assertThat(order.getTotalPrice()).isEqualByComparingTo("3.00");
            assertThat(order.getItems().get(0).getSize()).isEqualTo("Large");
        }

        @Test
        void sizeTheDrinkIsNotSoldInIsRejectedAndNothingIsSaved() {
            onMenu(1L, drink("Latte", true));

            assertThatThrownBy(() -> orderService.placeOrder(null, "Bob", List.of(1L), List.of("Medium"), List.of(1), null))
                    .isInstanceOf(InvalidOrderRequestException.class)
                    .hasMessageContaining("Latte is not sold in size 'Medium'")
                    .hasMessageContaining("[Regular, Large]");
            verify(orderRepository, never()).save(any());
        }

        @Test
        void unknownMenuItemIsRejected() {
            when(menuItemRepository.findById(99L)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> orderService.placeOrder(null, "Bob", List.of(99L), List.of("Regular"), List.of(1), null))
                    .isInstanceOf(MenuItemNotFoundException.class);
            verify(orderRepository, never()).save(any());
        }

        @Test
        void unavailableDrinkIsRejected() {
            onMenu(1L, drink("Latte", false));

            assertThatThrownBy(() -> orderService.placeOrder(null, "Bob", List.of(1L), List.of("Regular"), List.of(1), null))
                    .isInstanceOf(MenuItemUnavailableException.class)
                    .hasMessage("Latte is not available right now");
        }

        @Test
        void guestOrderWithoutANameIsRejected() {
            assertThatThrownBy(() -> orderService.placeOrder(null, " ", List.of(1L), List.of("Regular"), List.of(1), null))
                    .isInstanceOf(InvalidOrderRequestException.class)
                    .hasMessageContaining("guestName");
            verifyNoInteractions(menuItemRepository, orderRepository);
        }

        @Test
        void listsOfDifferentLengthsAreRejected() {
            assertThatThrownBy(() -> orderService.placeOrder(null, "Bob", List.of(1L, 2L), List.of("Regular"), List.of(1), null))
                    .isInstanceOf(InvalidOrderRequestException.class)
                    .hasMessageContaining("same length");
        }

        @Test
        void emptyBasketIsRejected() {
            assertThatThrownBy(() -> orderService.placeOrder(null, "Bob", List.of(), List.of(), List.of(), null))
                    .isInstanceOf(InvalidOrderRequestException.class);
        }

        @Test
        void quantityBelowOneIsRejected() {
            onMenu(1L, drink("Latte", true));

            assertThatThrownBy(() -> orderService.placeOrder(null, "Bob", List.of(1L), List.of("Regular"), List.of(0), null))
                    .isInstanceOf(InvalidOrderRequestException.class);
            verify(orderRepository, never()).save(any());
        }
    }

    @Nested
    class PickupTimes {

        private Order placeAt(LocalTime now, LocalTime pickup) {
            return serviceAt(now).placeOrder(null, "Bob", List.of(1L), List.of("Regular"), List.of(1), pickup);
        }

        @Test
        void validPickupTimeMakesAnAdvanceOrder() {
            onMenu(1L, drink("Latte", true));
            saveReturnsTheOrder();

            Order order = placeAt(LocalTime.of(10, 0), LocalTime.of(10, 30));

            assertThat(order.getPickupTime()).isEqualTo(LocalTime.of(10, 30));
            assertThat(order.isAdvanceOrder()).isTrue();
        }

        @Test
        void noPickupTimeMeansAsSoonAsPossible() {
            onMenu(1L, drink("Latte", true));
            saveReturnsTheOrder();

            Order order = placeAt(LocalTime.of(10, 0), null);

            assertThat(order.getPickupTime()).isNull();
            assertThat(order.isAdvanceOrder()).isFalse();
        }

        @Test
        void exactlyFifteenMinutesAheadIsAccepted() {
            onMenu(1L, drink("Latte", true));
            saveReturnsTheOrder();

            assertThat(placeAt(LocalTime.of(10, 0), LocalTime.of(10, 15)).getPickupTime())
                    .isEqualTo(LocalTime.of(10, 15));
        }

        @Test
        void lessThanFifteenMinutesAheadIsRejected() {
            assertThatThrownBy(() -> placeAt(LocalTime.of(10, 0), LocalTime.of(10, 5)))
                    .isInstanceOf(InvalidOrderRequestException.class)
                    .hasMessageContaining("at least 15 minutes from now (earliest: 10:15)");
        }

        @ParameterizedTest
        @CsvSource({"04:59", "23:01", "03:00"})
        void timesOutsideOpeningHoursAreRejected(LocalTime pickup) {
            assertThatThrownBy(() -> placeAt(LocalTime.of(10, 0), pickup))
                    .isInstanceOf(InvalidOrderRequestException.class)
                    .hasMessageContaining("between 05:00 and 23:00");
        }

        @Test
        void lateAtNightAnEarlierTimeTodayIsNotAccepted() {
            // At 23:50, now + 15 minutes wraps round to 00:05. Before the fix, 22:00 looked
            // "later than 00:05" and a pickup time in the past was accepted.
            assertThatThrownBy(() -> placeAt(LocalTime.of(23, 50), LocalTime.of(22, 0)))
                    .isInstanceOf(InvalidOrderRequestException.class)
                    .hasMessage("No pickup times are left today");
        }

        @Test
        void timeInThePastIsRejected() {
            assertThatThrownBy(() -> placeAt(LocalTime.of(14, 0), LocalTime.of(9, 0)))
                    .isInstanceOf(InvalidOrderRequestException.class);
        }
    }

    @Nested
    class ChangingStatus {

        @ParameterizedTest
        @CsvSource({"NEW, ACCEPTED", "ACCEPTED, PREPARING", "PREPARING, READY"})
        void allowedMoveIsSavedWithTheTimeOfTheChange(OrderStatus from, OrderStatus to) {
            stored(order(null, from));
            saveReturnsTheOrder();

            Order updated = orderService.updateOrderStatus(1L, to);

            assertThat(updated.getStatus()).isEqualTo(to);
            assertThat(updated.getLastStatusChange()).isEqualTo(TODAY.atTime(10, 0));
            assertThat(updated.isArchived()).isFalse();
        }

        @ParameterizedTest
        @EnumSource(value = OrderStatus.class, names = {"NEW", "ACCEPTED", "PREPARING", "READY"})
        void cancellingAnActiveOrderArchivesIt(OrderStatus from) {
            stored(order(null, from));
            saveReturnsTheOrder();

            Order updated = orderService.updateOrderStatus(1L, OrderStatus.CANCELLED);

            assertThat(updated.getStatus()).isEqualTo(OrderStatus.CANCELLED);
            assertThat(updated.isArchived()).isTrue();
        }

        @Test
        void skippingAStepIsRejectedAndNothingIsSaved() {
            stored(order(null, OrderStatus.NEW));

            assertThatThrownBy(() -> orderService.updateOrderStatus(1L, OrderStatus.READY))
                    .isInstanceOf(InvalidOrderStatusException.class)
                    .hasMessageContaining("Cannot change status from NEW to READY");
            verify(orderRepository, never()).save(any());
        }

        @ParameterizedTest
        @CsvSource({"COLLECTED, NEW", "COLLECTED, CANCELLED", "CANCELLED, ACCEPTED", "CANCELLED, COLLECTED"})
        void finishedOrdersCannotChange(OrderStatus from, OrderStatus to) {
            stored(order(null, from));

            assertThatThrownBy(() -> orderService.updateOrderStatus(1L, to))
                    .isInstanceOf(InvalidOrderStatusException.class)
                    .hasMessageContaining("already " + from);
        }

        @Test
        void askingForTheCurrentStatusChangesNothing() {
            Order order = order(null, OrderStatus.PREPARING);
            stored(order);

            assertThat(orderService.updateOrderStatus(1L, OrderStatus.PREPARING)).isSameAs(order);
            verify(orderRepository, never()).save(any());
        }

        @Test
        void unknownOrderIsReported() {
            when(orderRepository.findById(99L)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> orderService.updateOrderStatus(99L, OrderStatus.ACCEPTED))
                    .isInstanceOf(OrderNotFoundException.class)
                    .hasMessageContaining("99");
        }

        @Test
        void missingStatusIsRejected() {
            assertThatThrownBy(() -> orderService.updateOrderStatus(1L, null))
                    .isInstanceOf(InvalidOrderRequestException.class);
            verifyNoInteractions(orderRepository);
        }
    }

    @Nested
    class LoyaltyStamps {

        @Test
        void collectingAnOrderArchivesItAndAddsAStamp() {
            User alice = customer(3);
            stored(order(alice, OrderStatus.READY));
            saveReturnsTheOrder();

            Order updated = orderService.updateOrderStatus(1L, OrderStatus.COLLECTED);

            assertThat(updated.isArchived()).isTrue();
            assertThat(alice.getLoyaltyCount()).isEqualTo(4);
            assertThat(alice.getTotalCompletedOrders()).isEqualTo(1);
            verify(userRepository).save(alice);
        }

        @Test
        void theNinthStampCompletesTheCardAndTheCountStartsAgain() {
            User alice = customer(LOYALTY_BUY_COUNT - 1);
            stored(order(alice, OrderStatus.READY));
            saveReturnsTheOrder();

            orderService.updateOrderStatus(1L, OrderStatus.COLLECTED);

            assertThat(alice.getLoyaltyCount()).isZero();
        }

        @Test
        void guestsDoNotCollectStamps() {
            stored(order(null, OrderStatus.READY));
            saveReturnsTheOrder();

            orderService.updateOrderStatus(1L, OrderStatus.COLLECTED);

            verifyNoInteractions(userRepository);
        }

        @Test
        void aCancelledOrderEarnsNoStamp() {
            User alice = customer(3);
            stored(order(alice, OrderStatus.READY));
            saveReturnsTheOrder();

            orderService.updateOrderStatus(1L, OrderStatus.CANCELLED);

            assertThat(alice.getLoyaltyCount()).isEqualTo(3);
            verifyNoInteractions(userRepository);
        }
    }

    @Nested
    class Queries {

        @Test
        void activeOrdersAreNewAcceptedPreparingAndReady() {
            List<Order> active = List.of(order(null, OrderStatus.NEW));
            when(orderRepository.findByStatusIn(OrderStatus.ACTIVE)).thenReturn(active);

            assertThat(orderService.getActiveOrders()).isEqualTo(active);
        }

        @Test
        void customerSeesTheirOwnOrders() {
            User alice = customer(0);
            List<Order> orders = List.of(order(alice, OrderStatus.COLLECTED));
            when(orderRepository.findByCustomer(alice)).thenReturn(orders);

            assertThat(orderService.getOrdersForCustomer(alice)).isEqualTo(orders);
        }

        @Test
        void orderIsFoundById() {
            Order order = order(null, OrderStatus.NEW);
            stored(order);

            assertThat(orderService.getOrderById(1L)).isSameAs(order);
        }

        @Test
        void missingOrderIsReported() {
            when(orderRepository.findById(5L)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> orderService.getOrderById(5L)).isInstanceOf(OrderNotFoundException.class);
        }
    }

    @Test
    void changesUseTheInjectedClock() {
        stored(order(null, OrderStatus.NEW));
        saveReturnsTheOrder();

        LocalDateTime changed = serviceAt(LocalTime.of(16, 45)).updateOrderStatus(1L, OrderStatus.ACCEPTED)
                .getLastStatusChange();

        assertThat(changed).isEqualTo(TODAY.atTime(16, 45));
    }
}
