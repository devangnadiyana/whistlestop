package com.whistlestop.dto;

import com.whistlestop.entity.OrderStatus;

public class UpdateStatusRequest {
    private OrderStatus newStatus;

    public OrderStatus getNewStatus() {
        return newStatus;
    }

    public void setNewStatus(OrderStatus newStatus) {
        this.newStatus = newStatus;
    }
}
