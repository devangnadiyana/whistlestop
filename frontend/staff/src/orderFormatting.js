// Turns order data from the Spring Boot API into what the dashboard cards display.

/**
 * Converts backend order status names into CSS-friendly names.
 */
export function mapStatus(status) {
    switch (status) {
        case "NEW":
            return "new";
        case "ACCEPTED":
            return "accepted";
        case "PREPARING":
            return "in-progress";
        case "READY":
            return "ready";
        case "COLLECTED":
            return "completed";
        case "CANCELLED":
            return "cancelled";
        default:
            return "unknown";
    }
}

/**
 * Gets the pickup time from the order response.
 */
function getPickupTime(order) {
    return order.pickupTime || order.pickUpTime || null;
}

/**
 * Formats pickup time so it is easy for staff to read.
 */
export function formatPickupTime(time) {
    if (!time) return "Not set";

    const date = new Date(time);

    if (!Number.isNaN(date.getTime())) {
        return date.toLocaleTimeString("en-GB", {
            timeZone: "Europe/London",
            hour: "2-digit",
            minute: "2-digit",
        });
    }

    return String(time).slice(0, 5);
}

/**
 * Minutes after midnight of the pickup time, used to sort orders.
 * The backend sends a time of day such as "14:30:00", which `new Date()` cannot parse,
 * so the hours and minutes are read directly. Orders without a pickup time sort last.
 */
export function getPickupSortTime(order) {
    const pickupTime = getPickupTime(order);
    if (!pickupTime) return Number.MAX_SAFE_INTEGER;

    const clock = /^(\d{1,2}):(\d{2})/.exec(String(pickupTime));
    if (clock) return Number(clock[1]) * 60 + Number(clock[2]);

    const date = new Date(pickupTime);
    return Number.isNaN(date.getTime())
        ? Number.MAX_SAFE_INTEGER
        : date.getHours() * 60 + date.getMinutes();
}

/**
 * Prepares backend order data for the dashboard cards.
 */
export function formatOrders(data) {
    const formatted = data.map((order) => ({
        id: order.id,
        displayId: `#${order.id}`,
        backendStatus: order.status,
        status: mapStatus(order.status),
        orderTime: new Date(order.orderTime).toLocaleTimeString("en-GB", {
            timeZone: "Europe/London",
            hour: "2-digit",
            minute: "2-digit",
            second: "2-digit",
        }),
        pickupTime: formatPickupTime(getPickupTime(order)),
        pickupSortTime: getPickupSortTime(order),

        items:
            order.items?.map((item) => ({
                name: item.menuItem?.name || item.menuItemName || "Unknown item",
                quantity: item.quantity,
                size: item.size,
            })) || [],
    }));

    return formatted.sort((a, b) => a.pickupSortTime - b.pickupSortTime);
}
