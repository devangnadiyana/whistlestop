package com.whistlestop.exception;

/** The request is valid but a drink in it is marked unavailable right now. Mapped to 409. */
public class MenuItemUnavailableException extends RuntimeException {

    public MenuItemUnavailableException(String itemName) {
        super(itemName + " is not available right now");
    }
}
