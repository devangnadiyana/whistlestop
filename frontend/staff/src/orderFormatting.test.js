import { describe, expect, test } from "vitest";
import { formatOrders, formatPickupTime, getPickupSortTime, mapStatus } from "./orderFormatting";

function order(id, pickupTime, extra = {}) {
    return { id, status: "NEW", orderTime: "2026-04-28T09:00:00", pickupTime, items: [], ...extra };
}

describe("mapStatus", () => {
    test("maps every backend status to the name the cards use", () => {
        expect(["NEW", "ACCEPTED", "PREPARING", "READY", "COLLECTED", "CANCELLED"].map(mapStatus))
            .toEqual(["new", "accepted", "in-progress", "ready", "completed", "cancelled"]);
        expect(mapStatus("SOMETHING_ELSE")).toBe("unknown");
    });
});

describe("pickup times", () => {
    test("shows the backend's time of day as hours and minutes", () => {
        expect(formatPickupTime("14:30:00")).toBe("14:30");
        expect(formatPickupTime(null)).toBe("Not set");
    });

    test("sorts by time of day, which new Date() cannot parse", () => {
        expect(getPickupSortTime(order(1, "09:05:00"))).toBe(9 * 60 + 5);
        expect(getPickupSortTime(order(2, "14:30"))).toBe(14 * 60 + 30);
        expect(getPickupSortTime(order(3, null))).toBe(Number.MAX_SAFE_INTEGER);
    });
});

describe("formatOrders", () => {
    test("puts the earliest collection first and orders without a pickup time last", () => {
        const formatted = formatOrders([
            order(1, null),
            order(2, "15:00:00"),
            order(3, "08:45:00"),
        ]);

        expect(formatted.map((o) => o.id)).toEqual([3, 2, 1]);
        expect(formatted.map((o) => o.pickupTime)).toEqual(["08:45", "15:00", "Not set"]);
    });

    test("keeps the backend status and lists each item with its size", () => {
        const [formatted] = formatOrders([
            order(7, "10:00:00", {
                status: "PREPARING",
                items: [
                    { menuItem: { name: "Latte" }, quantity: 2, size: "LARGE" },
                    { quantity: 1, size: "REGULAR" },
                ],
            }),
        ]);

        expect(formatted.displayId).toBe("#7");
        expect(formatted.backendStatus).toBe("PREPARING");
        expect(formatted.status).toBe("in-progress");
        expect(formatted.items).toEqual([
            { name: "Latte", quantity: 2, size: "LARGE" },
            { name: "Unknown item", quantity: 1, size: "REGULAR" },
        ]);
    });
});
