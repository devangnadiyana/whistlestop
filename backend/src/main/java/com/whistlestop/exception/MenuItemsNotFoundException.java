package com.whistlestop.exception;

public class MenuItemsNotFoundException extends RuntimeException {

    public MenuItemsNotFoundException() {
        super("No menu items found");
    }
}

