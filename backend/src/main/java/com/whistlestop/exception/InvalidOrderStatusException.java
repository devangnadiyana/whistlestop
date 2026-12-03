package com.whistlestop.exception;

import com.whistlestop.entity.OrderStatus;

/** A status change the order lifecycle does not allow, such as NEW to READY. Mapped to 409. */
public class InvalidOrderStatusException extends RuntimeException {

    public InvalidOrderStatusException(String message) {
        super(message);
    }

    public InvalidOrderStatusException(OrderStatus current, OrderStatus requested) {
        this(current.isFinal()
                ? "Order is already " + current + " and cannot change status"
                : "Cannot change status from " + current + " to " + requested
                        + "; allowed: " + current.allowedNext());
    }
}
