# Whistlestop

A full-stack coffee shop management platform. Built as an MSc Computer Science group project at Newcastle University (CSC8019). Spring Boot REST API, React frontend, MySQL, JWT authentication, Docker Compose.

## My contribution

I wrote the order side of the backend. That includes:

* The `Order` and `OrderItem` entities and repositories
* The `OrderService` (place order and status transitions)
* The `OrderController` endpoints
* The order-related unit tests

The rest of the system (authentication, menu, staff, payment, both frontends) was written by my five teammates, listed at the bottom of this file.

## What the project does

* Customers and staff sign up and log in. Authentication uses JWT.
* Customers browse the menu, build an order, and place it.
* Each order moves through a lifecycle: NEW, ACCEPTED, PREPARING, READY, COLLECTED. CANCELLED is reachable from any active state. Invalid transitions are rejected.
* A scheduled job runs every minute and cancels orders left unattended in NEW or ACCEPTED for over 15 minutes.
* Pickup time is validated against the shop's opening hours and must be at least 15 minutes in the future.
* A loyalty counter increments when an order reaches COLLECTED and resets every 9 orders.

## Tech stack

* **Backend:** Java 17, Spring Boot 3, Spring Security, Spring Data JPA, MySQL 8, JWT (jjwt), Maven
* **Frontend:** React, Vite, JavaScript
* **Infrastructure:** Docker, Docker Compose
* **Testing:** JUnit 5, Mockito

## Running locally

Requires Docker Desktop.

```bash
docker compose up --build
```

The API runs on `http://localhost:8080`. MySQL runs in a sibling container.

Stop with `docker compose down` (keeps data) or `docker compose down -v` (wipes the database).

## Configuration

`CSC8019/src/main/resources/application.properties`:

| Property                   | Default | Notes                                              |
| -------------------------- | ------- | -------------------------------------------------- |
| `station.opening.hour`     | `5`     | Earliest pickup time (24h clock)                   |
| `station.closing.hour`     | `23`    | Latest pickup time (24h clock)                     |
| `order.autocancel.minutes` | `15`    | Stale-order threshold for the scheduled sweeper    |
| `loyalty.buy.count`        | `9`     | Free-coffee threshold; counter resets on reaching  |

## API headlines

The full endpoint list is in `CSC8019/README.md`. Main routes:

* `POST /api/v1/auth/register`, `POST /api/v1/auth/authenticate`, `DELETE /api/v1/auth/logout`
* `POST /api/orders/order`, `GET /api/orders/staff/active`, `PUT /api/orders/{orderId}/status`
* `GET /api/menu`, `POST /api/menu`, `PUT /api/menu/{id}`, `DELETE /api/menu/{id}`
* `GET /api/staff/orders`, `PATCH /api/staff/orders/{id}/status`

## Tests

```bash
cd CSC8019
./mvnw test
```

JUnit 5 with Mockito for the service layer and `@WebMvcTest` for controller slices.

## Group

Built as a 6-person group project. My teammates were:

* Yu-Hsuan Han
* Yuying Huang
* Jasper Kuo
* Lewis Robinson
* Jensen Yorke Hadley
