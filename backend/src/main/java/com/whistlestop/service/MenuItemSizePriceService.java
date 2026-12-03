package com.whistlestop.service;

import org.springframework.stereotype.Service;

import com.whistlestop.dto.MenuItemSizePriceRequest;
import com.whistlestop.dto.MenuItemSizePriceUpdateRequest;
import com.whistlestop.entity.MenuItem;
import com.whistlestop.entity.MenuItemSizePrice;
import com.whistlestop.exception.MenuItemNotFoundException;
import com.whistlestop.exception.MenuItemSizePriceNotFoundException;
import com.whistlestop.exception.NoFieldsProvidedException;
import com.whistlestop.repository.MenuItemRepository;
import com.whistlestop.repository.MenuItemSizePriceRepository;

@Service
public class MenuItemSizePriceService {

    private final MenuItemRepository menuItemRepository;
    private final MenuItemSizePriceRepository sizePriceRepository;

    public MenuItemSizePriceService(MenuItemRepository menuItemRepository,
                                    MenuItemSizePriceRepository sizePriceRepository) {
        this.menuItemRepository = menuItemRepository;
        this.sizePriceRepository = sizePriceRepository;
    }

    public MenuItemSizePrice createSizePrice(MenuItemSizePriceRequest request) {
        MenuItem menuItem = menuItemRepository.findById(request.getMenuItemId())
                .orElseThrow(() -> new MenuItemNotFoundException(request.getMenuItemId()));

        MenuItemSizePrice sizePrice = new MenuItemSizePrice(menuItem, request.getSize(), request.getPrice());
        menuItem.getSizePrices().add(sizePrice);
        // cascade persist on parent should save both, but explicitly save sizePrice for clarity
        return sizePriceRepository.save(sizePrice);
    }

    public MenuItemSizePrice updateSizePrice(Long id, MenuItemSizePriceUpdateRequest request) {
        MenuItemSizePrice existing = sizePriceRepository.findById(id)
                .orElseThrow(() -> new MenuItemSizePriceNotFoundException(id));

        boolean updated = false;

        if (request.getSize() != null) {
            existing.setSize(request.getSize());
            updated = true;
        }

        if (request.getPrice() != null) {
            existing.setPrice(request.getPrice());
            updated = true;
        }

        if (!updated) {
            throw new NoFieldsProvidedException("At least one field must be provided for update (size/price)");
        }

        return sizePriceRepository.save(existing);
    }
}
