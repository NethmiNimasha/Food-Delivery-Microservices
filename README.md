# 🍔 Event-Driven Food Delivery & Real-Time Order Tracking System

An event-driven, distributed food delivery backend built using **Java, Spring Boot, Apache Kafka, Redis Geospatial, MySQL, and Spring Cloud OpenFeign**.

The platform follows a microservices architecture, separating order management, restaurant operations, delivery partner matching, and real-time delivery tracking into four independent services.

The services communicate through synchronous REST APIs using OpenFeign and asynchronous event-driven messaging using Apache Kafka.

---

## 📌 Table of Contents

- [Project Overview](#-project-overview)
- [System Architecture](#-system-architecture)
- [Microservices](#-microservices)
- [Technology Stack](#-technology-stack)
- [Order Lifecycle](#-order-lifecycle)
- [System Workflow](#-system-workflow)
- [Service Communication](#-service-communication)
- [Kafka Event Topics](#-kafka-event-topics)
- [Database Design](#-database-design)
- [Project Structure](#-project-structure)
- [Getting Started](#-getting-started)
- [API Endpoints](#-api-endpoints)
- [Testing](#-testing)
- [Docker Deployment](#-docker-deployment)
- [Security and Reliability](#-security-and-reliability)
- [Future Enhancements](#-future-enhancements)
- [12-Week Implementation Roadmap](#-12-week-implementation-roadmap)

---

## 📖 Project Overview

The Food Delivery Platform provides a backend solution for managing the complete food delivery process, from placing an order to delivering food to the customer's location.

The system supports three main user types:

- **Customers:** Browse restaurants, place food orders, and track deliveries.
- **Restaurants:** Manage menus, accept orders, and update food preparation statuses.
- **Delivery Partners:** Receive delivery assignments, update availability, and share real-time GPS locations.

The platform uses Apache Kafka for asynchronous communication and Redis Geospatial for efficient geographical location searches.

### Key Objectives

- Develop independently deployable microservices.
- Implement event-driven communication using Apache Kafka.
- Manage high-frequency GPS updates using Redis.
- Discover nearby delivery partners using geospatial queries.
- Automate delivery partner assignment.
- Provide real-time delivery tracking.
- Maintain persistent order and restaurant information using MySQL.
- Ensure reliable communication between distributed services.

---

## 🏗️ System Architecture

The platform consists of four independent microservices supported by shared infrastructure components.

### High-Level Architecture

```text
                  CLIENT APPLICATIONS
        Customer App | Restaurant App | Driver App
                           |
                           |
                      REST APIs
                           |
       +-------------------+-------------------+
       |                   |                   |
       v                   v                   v
+---------------+  +----------------+  +----------------+
| Order         |  | Restaurant     |  | Delivery       |
| Management    |  | Management     |  | Matching       |
| Service       |  | Service        |  | Service        |
+---------------+  +----------------+  +----------------+
       |                   |                   |
       |                   |                   |
       +-------------------+-------------------+
                           |
                     APACHE KAFKA
                           |
                 Asynchronous Events
                           |
                  +-------------------+
                  | Delivery Tracking |
                  | Service           |
                  +-------------------+
                           |
                     REDIS GEO
                           |
                  Real-Time GPS Data

       +---------------------------------------+
       |             INFRASTRUCTURE            |
       |                                       |
       |       MySQL | Redis | Apache Kafka    |
       +---------------------------------------+
```

### Architecture Principles

- Independent microservice deployment.
- Separation of business responsibilities.
- Event-driven asynchronous communication.
- REST-based synchronous communication.
- Independent data ownership.
- Scalable GPS location processing.
- Fault-tolerant event processing.

---

## ⚙️ Microservices

### 1. Order Management Service

**Technology:** Spring Boot, Spring Data JPA, MySQL, Apache Kafka.

Responsible for managing customer food orders and their lifecycle.

**Responsibilities:**

- Create customer food orders.
- Retrieve order information.
- Calculate order totals.
- Manage order items.
- Maintain order statuses.
- Handle order cancellation.
- Publish `OrderCreated` events to Kafka.
- Process restaurant and delivery status updates.

**Example APIs:**

```http
POST /api/orders
GET /api/orders/{orderId}
GET /api/orders/customer/{customerId}
PATCH /api/orders/{orderId}/status
PATCH /api/orders/{orderId}/cancel
```

### 2. Restaurant Management Service

**Technology:** Spring Boot, Spring Data JPA, MySQL, Apache Kafka, OpenFeign.

Responsible for restaurant operations, menu management, and food preparation.

**Responsibilities:**

- Register and manage restaurants.
- Create and update restaurant menus.
- Manage food item availability.
- Receive new order events from Kafka.
- Accept or reject customer orders.
- Update food preparation statuses.
- Notify other services when food is ready.

**Example APIs:**

```http
POST /api/restaurants
GET /api/restaurants
GET /api/restaurants/{restaurantId}
POST /api/restaurants/{restaurantId}/menu
PATCH /api/menu/{itemId}/availability
PATCH /api/restaurant-orders/{orderId}/accept
PATCH /api/restaurant-orders/{orderId}/reject
PATCH /api/restaurant-orders/{orderId}/status
```

### 3. Delivery Matching Service

**Technology:** Spring Boot, Redis Geospatial, Apache Kafka, Spring Cloud OpenFeign.

Responsible for finding and assigning suitable delivery partners based on geographical proximity and availability.

**Responsibilities:**

- Discover available delivery partners.
- Search for nearby partners using Redis Geospatial.
- Calculate geographical distances.
- Filter partners based on availability.
- Select suitable delivery partners.
- Assign delivery partners to orders.
- Handle assignment acceptance and rejection.
- Publish delivery assignment events to Kafka.

**Example APIs:**

```http
GET /api/delivery-matching/nearby
POST /api/delivery-matching/assign
GET /api/delivery-matching/{assignmentId}
PATCH /api/delivery-matching/{assignmentId}/accept
PATCH /api/delivery-matching/{assignmentId}/reject
```

### 4. Delivery Tracking Service

**Technology:** Spring Boot, Redis Geospatial, Apache Kafka, WebSocket.

Responsible for processing delivery partner GPS coordinates and providing real-time delivery tracking.

**Responsibilities:**

- Receive delivery partner GPS coordinates.
- Store geographical positions in Redis.
- Update delivery partner locations.
- Retrieve current delivery partner locations.
- Search nearby delivery partners.
- Publish location update events.
- Provide real-time location updates to customers.

**Example APIs:**

```http
POST /api/delivery-tracking/location
GET /api/delivery-tracking/{partnerId}/location
GET /api/delivery-tracking/nearby
```

---

## 🛠️ Technology Stack

| Technology | Purpose |
|---|---|
| Java | Backend programming language |
| Spring Boot | Microservices development |
| Spring Data JPA | Database persistence |
| MySQL | Relational database |
| Redis | In-memory data storage |
| Redis Geospatial | Geographical location search |
| Apache Kafka | Event-driven communication |
| Spring Cloud OpenFeign | Inter-service REST communication |
| WebSocket | Real-time customer updates |
| Maven | Dependency management |
| JUnit 5 | Unit testing |
| Mockito | Mock-based testing |
| Testcontainers | Integration testing |
| Docker | Containerization |
| Docker Compose | Multi-container deployment |
| Swagger / OpenAPI | API documentation |
| Git & GitHub | Version control |

---

## 🔄 Order Lifecycle

The system manages the complete food delivery lifecycle through predefined order statuses.

```text
ORDER_PLACED
     |
     v
RESTAURANT_ACCEPTED
     |
     v
PREPARING
     |
     v
READY_FOR_PICKUP
     |
     v
DELIVERY_PARTNER_ASSIGNED
     |
     v
PICKED_UP
     |
     v
OUT_FOR_DELIVERY
     |
     v
DELIVERED
```

Alternative terminal statuses:

- `REJECTED`
- `CANCELLED`

Each status transition is validated to prevent invalid order lifecycle changes.

---

## 🔁 System Workflow

### Complete Order-to-Delivery Workflow

**Step 1: Customer places an order**

The customer selects food items and submits an order.

The Order Management Service validates the request and saves the order in MySQL.

**Step 2: Publish order event**

The Order Management Service publishes an `OrderCreated` event to Apache Kafka.

**Step 3: Restaurant receives the order**

The Restaurant Management Service consumes the event and processes the order.

**Step 4: Restaurant accepts the order**

The restaurant accepts or rejects the order and updates the preparation status.

**Step 5: Food preparation**

The restaurant prepares the food and publishes a `FoodReady` event when the order is ready.

**Step 6: Find nearby delivery partners**

The Delivery Matching Service searches for available delivery partners using Redis Geospatial.

**Step 7: Assign delivery partner**

The matching algorithm selects a suitable delivery partner based on distance and availability.

**Step 8: Delivery partner accepts assignment**

The delivery partner accepts the assignment and receives the pickup information.

**Step 9: Real-time GPS tracking**

The Delivery Tracking Service receives GPS coordinates and updates Redis.

**Step 10: Customer tracks delivery**

The customer receives live delivery location updates through WebSocket.

**Step 11: Complete delivery**

After successful delivery, the Order Management Service updates the order status to `DELIVERED`.

---

## 🔗 Service Communication

The system uses two communication approaches.

### Synchronous Communication

**Technology:** REST API + Spring Cloud OpenFeign.

Used when a service needs an immediate response from another service.

Examples:

- Retrieving delivery partner information.
- Checking restaurant details.
- Retrieving current delivery information.

### Asynchronous Communication

**Technology:** Apache Kafka.

Used for event-based communication between independent services.

Examples:

- Order creation notifications.
- Restaurant acceptance notifications.
- Food preparation updates.
- Delivery partner assignments.
- Order lifecycle updates.

---

## 📩 Kafka Event Topics

| Kafka Topic | Description |
|---|---|
| `order-created` | New customer order notification |
| `restaurant-accepted` | Restaurant accepts an order |
| `food-ready` | Food is ready for pickup |
| `delivery-assigned` | Delivery partner assignment |
| `delivery-location-updated` | Delivery partner GPS update |
| `order-status-updated` | Order lifecycle status change |

### Example Event: OrderCreated

```json
{
  "eventId": "event-001",
  "eventType": "OrderCreated",
  "orderId": "order-101",
  "customerId": "customer-101",
  "restaurantId": "restaurant-101",
  "totalAmount": 2500.00,
  "timestamp": "2026-11-28T10:30:00"
}
```

### Example Event: DeliveryAssigned

```json
{
  "eventId": "event-002",
  "eventType": "DeliveryAssigned",
  "orderId": "order-101",
  "deliveryPartnerId": "partner-101",
  "status": "ASSIGNED",
  "timestamp": "2026-11-28T10:45:00"
}
```

---

## 🗄️ Database Design

The platform uses MySQL for persistent business data and Redis for high-frequency geographical information.

### Order Management Database

| Table | Description |
|---|---|
| `orders` | Customer order information |
| `order_items` | Food items associated with orders |
| `order_status_history` | Order lifecycle history |

### Restaurant Management Database

| Table | Description |
|---|---|
| `restaurants` | Restaurant information |
| `menu_items` | Restaurant food items |
| `restaurant_orders` | Restaurant order processing information |

### Delivery Matching Database

| Table | Description |
|---|---|
| `delivery_assignments` | Delivery assignment records |
| `partner_availability` | Delivery partner availability |

### Delivery Tracking – Redis

Redis stores frequently updated geographical data.

Example Redis Geospatial command:

```redis
GEOADD delivery:partners 79.8612 6.9271 partner-101
```

Search nearby partners:

```redis
GEOSEARCH delivery:partners
FROMLONLAT 79.8612 6.9271
BYRADIUS 5 km
ASC
```

Redis stores the latest delivery partner coordinates for efficient location retrieval.

---

## 📁 Project Structure

```text
food-delivery-platform/
│
├── order-management-service/
│   ├── src/main/java/
│   │   └── com/fooddelivery/order/
│   │       ├── controller/
│   │       ├── service/
│   │       ├── entity/
│   │       ├── repository/
│   │       ├── dto/
│   │       ├── kafka/
│   │       ├── exception/
│   │       └── config/
│   └── pom.xml
│
├── restaurant-management-service/
│   ├── src/main/java/
│   │   └── com/fooddelivery/restaurant/
│   │       ├── controller/
│   │       ├── service/
│   │       ├── entity/
│   │       ├── repository/
│   │       ├── dto/
│   │       ├── kafka/
│   │       ├── exception/
│   │       └── config/
│   └── pom.xml
│
├── delivery-matching-service/
│   ├── src/main/java/
│   │   └── com/fooddelivery/matching/
│   │       ├── controller/
│   │       ├── service/
│   │       ├── client/
│   │       ├── redis/
│   │       ├── kafka/
│   │       ├── dto/
│   │       └── config/
│   └── pom.xml
│
├── delivery-tracking-service/
│   ├── src/main/java/
│   │   └── com/fooddelivery/tracking/
│   │       ├── controller/
│   │       ├── service/
│   │       ├── redis/
│   │       ├── kafka/
│   │       ├── websocket/
│   │       ├── dto/
│   │       └── config/
│   └── pom.xml
│
├── docker-compose.yml
├── .env.example
└── README.md
```

---

## 🚀 Getting Started

### Prerequisites

Install the following software:

- Java 17 or later (matching the configured Spring Boot version).
- Maven.
- MySQL.
- Redis.
- Apache Kafka.
- Docker and Docker Compose.
- IntelliJ IDEA or another Java IDE.
- Git.

### 1. Clone the repository

```bash
git clone <YOUR_GITHUB_REPOSITORY_URL>
```

Navigate to the project:

```bash
cd food-delivery-platform
```

### 2. Configure environment variables

Create a `.env` file using `.env.example` as a reference.

Configure:

```env
MYSQL_HOST=localhost
MYSQL_PORT=3306
MYSQL_USER=root
MYSQL_PASSWORD=your_password

REDIS_HOST=localhost
REDIS_PORT=6379

KAFKA_BOOTSTRAP_SERVERS=localhost:9092
```

Do not commit real credentials or secrets to GitHub.

### 3. Start infrastructure services

Start MySQL, Redis and Kafka using Docker Compose or your local installations.

```bash
docker compose up -d
```

### 4. Build the microservices

Build each Spring Boot application:

```bash
mvn clean install
```

### 5. Run the services

Run each microservice independently using:

```bash
mvn spring-boot:run
```

Start the infrastructure before starting the application services.

---

## 🔌 API Endpoints

The following are proposed API routes for the platform.

| Service | Endpoint | Method | Purpose |
|---|---|---|---|
| Order | `/api/orders` | POST | Create order |
| Order | `/api/orders/{id}` | GET | Retrieve order |
| Order | `/api/orders/{id}/cancel` | PATCH | Cancel order |
| Restaurant | `/api/restaurants` | POST | Create restaurant |
| Restaurant | `/api/restaurants` | GET | Retrieve restaurants |
| Restaurant | `/api/restaurants/{id}/menu` | POST | Add menu item |
| Matching | `/api/delivery-matching/nearby` | GET | Find nearby partners |
| Matching | `/api/delivery-matching/assign` | POST | Assign delivery partner |
| Tracking | `/api/delivery-tracking/location` | POST | Update GPS location |
| Tracking | `/api/delivery-tracking/{id}/location` | GET | Retrieve GPS location |

API documentation will be available through Swagger UI when configured.

---

## 🧪 Testing

Testing is integrated throughout development to ensure reliability and correctness.

### Unit Testing

**Tools:** JUnit 5 and Mockito.

Tests individual business logic components.

Examples:

- Order total calculation.
- Order status transitions.
- Restaurant acceptance/rejection.
- Delivery partner selection.
- GPS coordinate validation.

### Integration Testing

**Tools:** Spring Boot Test and Testcontainers.

Validates communication with:

- MySQL.
- Redis.
- Apache Kafka.
- REST APIs.
- OpenFeign clients.

### End-to-End Testing

**Tool:** REST Assured.

Validates complete business workflows.

Example:

1. Create a customer order.
2. Send order event to Kafka.
3. Restaurant accepts the order.
4. Restaurant publishes food-ready event.
5. Matching service assigns a delivery partner.
6. Delivery partner updates GPS coordinates.
7. Customer receives location updates.
8. Order is marked as delivered.

---

## 🐳 Docker Deployment

Docker Compose is used to manage the application services and infrastructure.

Expected containers:

- Order Management Service.
- Restaurant Management Service.
- Delivery Matching Service.
- Delivery Tracking Service.
- MySQL.
- Redis.
- Apache Kafka.

Start all containers:

```bash
docker compose up --build -d
```

Check running containers:

```bash
docker compose ps
```

View logs:

```bash
docker compose logs -f
```

Stop containers:

```bash
docker compose down
```

---

## 🔐 Security and Reliability

Planned security and reliability improvements include:

- Spring Security and JWT authentication.
- Role-based access control.
- Input validation.
- Global exception handling.
- Kafka retry mechanisms.
- Dead-letter topics for failed events.
- Idempotent Kafka consumers.
- Transactional Outbox pattern.
- Resilience4j circuit breakers.
- Secure environment-based configuration.

---

## 🌟 Future Enhancements

- Online payment integration.
- Automated refund processing.
- Restaurant ratings and reviews.
- Delivery partner ratings.
- Advanced delivery route optimization.
- Estimated delivery time calculation.
- Push notifications.
- Admin dashboard.
- Centralized monitoring using Prometheus and Grafana.
- Distributed tracing using Zipkin or OpenTelemetry.
- Kubernetes deployment.

---

## 📅 12-Week Implementation Roadmap

| Week | Implementation |
|---|---|
| Week 1 | Architecture design and project initialization |
| Week 2 | Database and infrastructure configuration |
| Week 3 | Order Management Service – Part 1 |
| Week 4 | Order Management Service – Part 2 |
| Week 5 | Restaurant Management Service |
| Week 6 | Delivery Tracking Service – Part 1 |
| Week 7 | Delivery Tracking Service – Part 2 |
| Week 8 | Delivery Matching Service – Part 1 |
| Week 9 | Delivery Matching Service – Part 2 |
| Week 10 | Kafka and microservice integration |
| Week 11 | Unit, integration and end-to-end testing |
| Week 12 | Docker deployment and documentation |

**Total Development Duration:** 12 Weeks

**Total Estimated Effort:** 192 Hours

---

## 👨‍💻 Development Approach

This project follows an iterative development approach, with each microservice implemented and tested independently before full system integration.

The main focus is on:

- Clean architecture.
- Microservices design principles.
- Event-driven architecture.
- Distributed system communication.
- Real-time geospatial processing.
- Reliable data persistence.
- Automated testing.
- Containerized deployment.

---

## 📌 Project Status

**Development in progress.**

Features and implementation details will be updated as development progresses.

---

## 📄 License

This project is developed for educational and portfolio purposes.
