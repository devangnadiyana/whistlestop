# Whistlestop API reference

The Spring Boot backend. See the [main README](../README.md) for how to run it.
Base URL when running locally: `http://localhost:8080`.

## Errors

Errors come back as JSON with a status code:

```json
{ "status": 409, "error": "Conflict", "message": "Cannot change status from NEW to READY; allowed: [ACCEPTED, CANCELLED]" }
```

| Code | When |
|------|------|
| `400` | The request is malformed or breaks a rule: lists of different lengths, a quantity below 1, an unknown size, a pickup time outside opening hours |
| `401` | The endpoint needs a login and the request has no valid token |
| `404` | No order or menu item with that id |
| `409` | The order's current status does not allow the change, or a drink is unavailable right now |

---

## Authentication

| Method | URL | Description |
|--------|-----|-------------|
| `POST` | `/api/v1/auth/register` | Register a new account |
| `POST` | `/api/v1/auth/authenticate` | Log in and receive a JWT |
| `DELETE` | `/api/v1/auth/logout` | Log out and invalidate the current token |

**POST /api/v1/auth/register**
```json
{
  "firstname": "John",
  "lastname": "Doe",
  "email": "john@example.com",
  "password": "secret123",
  "role": "CUSTOMER"
}
```
`role` is `CUSTOMER` or `STAFF`. Returns `{ "token": "...", "role": "CUSTOMER", "name": "John Doe" }`.

**POST /api/v1/auth/authenticate**
```json
{ "email": "john@example.com", "password": "secret123" }
```
Returns the same shape as register.

**DELETE /api/v1/auth/logout** needs `Authorization: Bearer <token>`. The token is blacklisted. Returns `204`.

Send the token as `Authorization: Bearer <token>` on later requests.

---

## Orders

| Method | URL | Description |
|--------|-----|-------------|
| `POST` | `/api/orders/order` | Place an order |
| `GET` | `/api/orders/{orderId}` | One order (the customer's progress page polls this) |
| `GET` | `/api/orders/mine` | The logged-in customer's orders (`401` without a token) |
| `GET` | `/api/orders/staff/active` | Orders that are `NEW`, `ACCEPTED`, `PREPARING` or `READY` |
| `PUT` | `/api/orders/{orderId}/status` | Change an order's status |

**POST /api/orders/order**
```json
{
  "guestName": "John",
  "menuItemIds": [1, 2],
  "sizes": ["Regular", "Large"],
  "quantities": [1, 2],
  "pickupTime": "14:30"
}
```
* The lists describe the basket line by line and must be the same length. Each quantity is 1 to 50.
* Sizes must be ones the drink is sold in, matched ignoring case.
* Prices come from the menu, never from the request.
* With a customer's token, the order is linked to their account and `guestName` is not needed. Without a token it is a guest order and `guestName` is required. There is no customer id in the body, so nobody can order as someone else.
* `pickupTime` is optional. It must be within opening hours (05:00 to 23:00 by default) and at least 15 minutes from now.

Returns `201 Created` with a `Location` header and the order (shortened here):

```json
{
  "id": 42,
  "status": "NEW",
  "guestName": "John",
  "totalPrice": 8.50,
  "pickupTime": "14:30:00",
  "advanceOrder": true,
  "items": [
    { "size": "Regular", "quantity": 1, "unitPrice": 2.50, "lineTotal": 2.50, "menuItem": { "itemId": 1, "name": "Latte" } }
  ]
}
```

**PUT /api/orders/{orderId}/status**
```json
{ "newStatus": "ACCEPTED" }
```

The allowed moves:
```
NEW        -> ACCEPTED or CANCELLED
ACCEPTED   -> PREPARING or CANCELLED
PREPARING  -> READY or CANCELLED
READY      -> COLLECTED or CANCELLED
COLLECTED  (final)
CANCELLED  (final)
```
Any other move is refused with `409`. Asking for the status the order already has changes nothing.
Collected and cancelled orders are archived. Collecting a logged-in customer's order adds a loyalty stamp.
Orders left in `NEW` or `ACCEPTED` for more than 15 minutes are cancelled automatically.

---

## Staff orders

The staff dashboard uses these. Status changes go through the same code as `PUT /api/orders/{orderId}/status`, so the rules above apply.

| Method | URL | Description |
|--------|-----|-------------|
| `GET` | `/api/staff/orders` | Active orders, newest first |
| `GET` | `/api/staff/orders/archive` | Collected and cancelled orders |
| `PATCH` | `/api/staff/orders/{id}/status?status={STATUS}` | Change an order's status |

Example: `PATCH /api/staff/orders/5/status?status=PREPARING`

---

## Menu

| Method | URL | Description |
|--------|-----|-------------|
| `GET` | `/api/menu` | All menu items with their sizes and prices |
| `GET` | `/api/menu/{id}` | One menu item |
| `POST` | `/api/menu` | Create a menu item |
| `PUT` | `/api/menu/{id}` | Update a menu item |
| `DELETE` | `/api/menu/{id}` | Soft-delete a menu item |

**POST /api/menu** takes `multipart/form-data`:
```
name        String  (required, max 200)
description String  (required, max 2000)
imgUrl      String  (required, max 2048)
rating      Decimal (required, 0.0 to 5.0, 1 decimal place)
category    String  (required, max 100)
itemCount   Integer (required, >= 0)
```

**PUT /api/menu/{id}** takes `multipart/form-data` or JSON. Every field is optional, plus `isAvailable` (true/false).

## Menu sizes and prices

Each size of a drink is its own record, so a drink can have any set of sizes.

| Method | URL | Description |
|--------|-----|-------------|
| `POST` | `/api/menu/size-prices` | Add a size and price to a menu item |
| `PUT` | `/api/menu/size-prices/{id}` | Change a size or price |

**POST /api/menu/size-prices**
```
menuItemId  Long    (required)
size        String  (required, e.g. "Regular" or "Large")
price       Decimal (required, 0.00 to 1000.00, 2 decimal places)
```
