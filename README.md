# Whistlestop

[![CI](https://github.com/devangnadiyana/whistlestop/actions/workflows/ci.yml/badge.svg)](https://github.com/devangnadiyana/whistlestop/actions/workflows/ci.yml)

An ordering system for the Whistlestop Coffee Hut at Cramlington station. Customers order ahead from their phone and pick a collection time. Staff run the orders from a live dashboard.
MSc Computer Science group project (CSC8019) at Newcastle University, built in 2026 by a team of six developers working in Scrum sprints.

## My part

I owned the order service in the backend:

* the `Order` and `OrderItem` entities and their repositories
* `OrderService` and `OrderController`: placing an order, listing active orders, changing an order's status
* the order lifecycle as a state machine, and the service rejecting any move it does not allow
* the order tests (JUnit 5 and Mockito)

My five teammates wrote the rest: authentication, the menu, the staff endpoints, payments and both frontends. They are listed at the bottom.

## What it does

* **Customers** browse the menu, choose sizes, pick a collection time, pay through the module's HorsePay test service and watch their order's progress.
* **Staff** see live orders (refreshed every 3 seconds), move them through the stages, look back through the archive and manage the menu.
* **Loyalty.** A logged-in customer gets a stamp for each collected order. Every 9th stamp completes a card.
* **Housekeeping.** Orders left in NEW or ACCEPTED for 15 minutes are cancelled automatically.

## The order lifecycle

```mermaid
stateDiagram-v2
    [*] --> NEW : customer places the order
    NEW --> ACCEPTED
    ACCEPTED --> PREPARING
    PREPARING --> READY
    READY --> COLLECTED : loyalty stamp
    NEW --> CANCELLED
    ACCEPTED --> CANCELLED
    PREPARING --> CANCELLED
    READY --> CANCELLED
    COLLECTED --> [*]
    CANCELLED --> [*]
```

The rules are written down once, in `OrderStatus.allowedNext()`. Every status change, whether it comes from the order API, the staff dashboard or the auto-cancel job, goes through `OrderService.updateOrderStatus`. That method checks the move, records when it happened, archives finished orders and awards the loyalty stamp. A move the rules do not allow, such as NEW straight to READY, is refused with `409 Conflict` and the list of moves that are allowed.

## How it fits together

```mermaid
flowchart LR
    customer["Customer app<br/>React · port 3000"] -- "REST, JWT" --> api
    staff["Staff dashboard<br/>React + Vite · port 5173"] -- "REST via the dev server proxy" --> api
    api["Spring Boot API<br/>Java 21 · port 8080"] --> db[("MySQL 8.4")]
    api -- "payments" --> horsepay["HorsePay test service"]
```

| Part | Stack |
|------|-------|
| Backend | Java 21, Spring Boot 4, Spring Security with JWT, Spring Data JPA (Hibernate), MySQL 8.4, Maven |
| Customer app | React 19, React Router, Create React App |
| Staff dashboard | React 19, Vite |
| Tests | JUnit 5, Mockito, AssertJ, MockMvc, H2 · Jest and React Testing Library · Vitest |
| Delivery | Docker Compose, GitHub Actions |

## Run it

You need Docker.

```bash
docker compose up --build
```

* Customer app: http://localhost:3000
* Staff dashboard: http://localhost:5173 (register a staff account on its login page)
* API: http://localhost:8080, for example http://localhost:8080/api/menu

The menu is seeded on first start. `docker compose down` stops everything. Add `-v` to wipe the database too.

To work on one part without Docker: start only the database with `docker compose up mysql`, then run the API with `cd backend && ./mvnw spring-boot:run`, and the frontends with `npm install && npm start` in `frontend/customer` or `npm install && npm run dev` in `frontend/staff`.

## Tests

```bash
cd backend && ./mvnw test           # unit tests, plus an integration test on an in-memory H2 database
cd frontend/customer && npm test
cd frontend/staff && npm test
```

* **Order lifecycle:** every one of the 36 possible moves between the six statuses is checked against the table above.
* **Order service:** totals, sizes, unavailable drinks, guest and customer orders, pickup times (including the midnight case), archiving and loyalty stamps, with the time of day fixed through an injected `Clock`.
* **HTTP layer:** `@WebMvcTest` tests for status codes and JSON error bodies (400, 401, 404, 409).
* **Integration:** the whole application starts on H2 with the real security filters. A customer registers, orders, and the staff dashboard's endpoints move the order through every stage. The test then checks the loyalty stamp in the database.
* **Frontends:** basket rules and the sign-in page (Jest), order formatting and sorting for the dashboard (Vitest).

GitHub Actions runs four jobs on every push: the backend tests, the two frontends (tests, lint and production builds), and a full-stack job. The full-stack job builds every Docker image, starts the system with MySQL and runs [`scripts/smoke-test.sh`](scripts/smoke-test.sh), which places a real order and walks it through every stage.

## API

The main endpoints are below. The full reference, with request and response bodies, is in [backend/README.md](backend/README.md).

| Method | URL | What it does |
|--------|-----|--------------|
| `POST` | `/api/v1/auth/register`, `/api/v1/auth/authenticate` | Sign up or log in, returns a JWT |
| `GET` | `/api/menu` | The menu with sizes and prices |
| `POST` | `/api/orders/order` | Place an order (linked to the customer when a JWT is sent) |
| `GET` | `/api/orders/{id}` | One order, polled by the customer's progress page |
| `GET` | `/api/orders/mine` | The logged-in customer's orders |
| `PUT` | `/api/orders/{id}/status` | Change status, for example `{"newStatus": "ACCEPTED"}` |
| `GET` | `/api/staff/orders`, `/api/staff/orders/archive` | Live and archived orders for the dashboard |
| `PATCH` | `/api/staff/orders/{id}/status?status=READY` | Change status from the dashboard |

## Settings

Docker Compose has a working default for each of these. To change them, put them in a `.env` file next to `docker-compose.yml`.

| Variable | What it is |
|----------|------------|
| `JWT_SECRET` | Base64 key that signs login tokens. The default is for local use only. |
| `DB_USER`, `DB_PASSWORD`, `MYSQL_ROOT_PASSWORD` | MySQL credentials |
| `REACT_APP_API_URL` | Where the customer app finds the API (default `http://localhost:8080`) |
| `API_PROXY_TARGET` | Where the staff dashboard's dev server forwards `/api` calls |

Opening hours, the auto-cancel delay and the loyalty card size are in `backend/src/main/resources/application.properties`.

## Known limitations

* **Staff endpoints are open.** `/api/staff/**` and menu changes do not check for a staff token, and anyone can register as staff. The next step is to require the `STAFF` role on those routes and stop staff accounts being created from the public sign-up.
* **Auto-cancel is too eager for advance orders.** An order booked for collection hours later is still cancelled if it sits in ACCEPTED for 15 minutes.
* **Loyalty cards are counted but not redeemed.** There is no way to spend a completed card yet.
* **Payments** go to the module's HorsePay test service, not a real payment provider.

## History

Built in spring 2026 for CSC8019. After the module ended I cleaned the repository up:

* one copy of each frontend instead of three, a meaningful Java package, and no committed zip files
* the staff service had its own copy of the status rules. It now calls the order service, which fixed two bugs: loyalty stamps were never awarded for orders collected from the dashboard, and orders collected through the order API were never archived
* the customer app never sent who was logged in, so customers' orders were saved as guest orders. Orders are now linked to the account through the JWT
* errors return proper status codes and JSON instead of a 500
* request validation, a midnight bug in the pickup-time check, and the pickup time read through a `Clock`
* the JWT key and database settings moved to environment variables
* frontend fixes: lint errors, an effect that reset the dashboard tab, sorting by pickup time
* Docker images that build from a clean clone, the H2 integration test, the smoke test and CI

## Team

Yu-Hsuan Han, Yuying Huang, Jasper Kuo, Lewis Robinson, Jensen Yorke Hadley and Devang Nadiyana.
