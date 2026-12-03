package com.whistlestop.repository;

import com.whistlestop.entity.Order;
import com.whistlestop.entity.OrderStatus;
import com.whistlestop.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

/** Spring Data writes the SQL for each method from its name. */
public interface OrderRepository extends JpaRepository<Order, Long> {

    List<Order> findByCustomer(User customer);

    List<Order> findByStatusIn(Collection<OrderStatus> statuses);

    List<Order> findByStatusInOrderByOrderTimeDesc(Collection<OrderStatus> statuses);

    /** Used by the auto-cancel job to find orders whose status has not changed since the cutoff. */
    List<Order> findByStatusInAndLastStatusChangeBefore(Collection<OrderStatus> statuses, LocalDateTime cutoff);

    List<Order> findByArchivedTrueOrderByOrderTimeDesc();
}
