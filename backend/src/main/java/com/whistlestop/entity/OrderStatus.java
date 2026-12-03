package com.whistlestop.entity;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * The stages an order goes through, and the moves allowed between them.
 *
 * <pre>
 * NEW -> ACCEPTED -> PREPARING -> READY -> COLLECTED
 *  \________\___________\__________\_____-> CANCELLED
 * </pre>
 *
 * Each active stage can only move forward one step or be cancelled, so staff cannot skip a
 * step by mistake. COLLECTED and CANCELLED are final. This enum is the single place the
 * rules are written down; every status change in the app is checked against it.
 */
public enum OrderStatus {
    NEW,
    ACCEPTED,
    PREPARING,
    READY,
    COLLECTED,
    CANCELLED;

    /** Orders that staff still have to deal with, in workflow order. */
    public static final List<OrderStatus> ACTIVE = List.of(NEW, ACCEPTED, PREPARING, READY);

    /** The statuses an order in this status may move to. Empty for a final status. */
    public Set<OrderStatus> allowedNext() {
        return switch (this) {
            case NEW -> EnumSet.of(ACCEPTED, CANCELLED);
            case ACCEPTED -> EnumSet.of(PREPARING, CANCELLED);
            case PREPARING -> EnumSet.of(READY, CANCELLED);
            case READY -> EnumSet.of(COLLECTED, CANCELLED);
            case COLLECTED, CANCELLED -> EnumSet.noneOf(OrderStatus.class);
        };
    }

    public boolean canMoveTo(OrderStatus next) {
        return next != null && allowedNext().contains(next);
    }

    /** True for COLLECTED and CANCELLED, which no order can leave. */
    public boolean isFinal() {
        return allowedNext().isEmpty();
    }
}
