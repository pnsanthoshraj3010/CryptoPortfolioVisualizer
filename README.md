# CryptoPulse — Cryptocurrency Portfolio & Profit/Loss Visualizer (INR)

A full-stack Spring Boot + PostgreSQL web application for tracking cryptocurrency holdings, spot **BUY/SELL** transactions, **Weighted-Average Cost Basis**, **Realised & Unrealised Profit/Loss**, live **INR (`₹`)** market valuations via CoinGecko, and price-target watchlists from a single deployable application.

---

## Features

- **Secure User Authentication**: Registration and login powered by **Spring Security**, `BCrypt` password hashing (strength `12`), HTTP-only `JSESSIONID` session cookies, and SPA CSRF protection (`XSRF-TOKEN`).
- **Strict User-Specific Data Isolation**: Every portfolio calculation, transaction CRUD operation, and watchlist alert is scoped strictly to the authenticated `user_id`.
- **Precision Financial Accounting (`BigDecimal`)**:
  - Uses **Weighted-Average Cost Basis (WAC)** across multiple purchases at different prices and fees.
  - Computes **Realised P/L**, **Unrealised P/L**, **Net P/L**, **Return %**, and **24h Portfolio Delta** without floating-point (`double`/`float`) arithmetic.
  - Enforces **chronological oversell protection** across creates, edits, and deletions (prevents selling more units than held at any historical timestamp).
- **Live CoinGecko Market Integration (INR)**:
  - Fetches live INR prices, market cap, 24h/7d change, 7-day sparklines, and historical price charts.
  - Supports dynamic coin search via CoinGecko `/search` with automatic asset catalog expansion.
  - Includes **Caffeine in-memory caching (`90s` TTL)**, configurable HTTP connect/read timeouts, **HTTP 429 rate-limit cooldown**, manual refresh (`POST /api/market/refresh`), `60s` periodic frontend refresh, and **PostgreSQL `price_cache` fallback** so portfolios and saved transactions remain accessible even when CoinGecko is unavailable.
- **Responsive Dark Finance Dashboard**:
  - Collapsible desktop sidebar, mobile slide-out drawer, and responsive CSS Grid layouts across desktop, tablet, and mobile viewports.
  - Interactive **Chart.js** portfolio performance line chart (`7D`/`30D`/`90D`/`1Y`), asset allocation doughnut chart, historical coin price vs. weighted-average buy line chart, and realised vs. unrealised P/L bar chart.
  - Watchlist with customizable `ABOVE`/`BELOW` INR price targets and CSV export for the transaction ledger.

---

## Tech Stack

| Layer | Technologies |
| :--- | :--- |
| **Backend** | Java 21, Spring Boot 3.4.5 (Web, Data JPA, Security, Validation, Cache, Actuator) |
| **Database & Migrations** | PostgreSQL, Flyway (`V1__init.sql`), H2 (PostgreSQL mode for tests) |
| **Caching & HTTP Client** | Caffeine Cache, Spring `RestClient`, CoinGecko REST API v3 |
| **Frontend** | Semantic HTML5, CSS3 (Custom Properties, Grid/Flexbox), Vanilla ES Modules, Chart.js 4 |
| **Build & Testing** | Maven, JUnit 5, Mockito, Spring MockMvc, `MockRestServiceServer` |

| **Deployment & CI** | Multi-stage Docker, Docker Compose, Render (`render.yaml`), GitHub Actions CI |

---

## Architecture

The application runs as a **single Spring Boot JAR** serving both the static frontend (`src/main/resources/static/`) and the REST API (`/api/**`) on the same origin:

```mermaid
flowchart TD
    Browser["Browser (HTML / CSS / Vanilla JS + Chart.js)"]
    subgraph App["Spring Boot Application (Docker Container)"]
        Static["Static UI Handler"]
        Security["Spring Security (BCrypt + Session Cookie + CSRF)"]
        API["REST Controllers (/api/**)"]
        Services["Domain Services (WAC P/L, Portfolio, Market, Watchlist)"]
        Cache["Caffeine Cache (90s TTL)"]
        JPA["Spring Data JPA + Flyway"]
    end
    DB[("PostgreSQL (users, assets, transactions, watchlist_items, price_cache)")]
    CG["CoinGecko REST API v3 (INR)"]

    Browser -->|HTTP/HTTPS| Static
    Browser -->|JSON + XSRF-TOKEN| Security
    Security --> API
    API --> Services
    Services --> Cache
    Services --> JPA
    JPA --> DB
    Services -->|RestClient + 429 Cooldown| CG
```

---

## Project Structure

```text
CryptoPortfolioVisualizer/
├── .github/workflows/ci.yml   # GitHub Actions CI (mvn test & package)
├── .dockerignore
├── .env.example               # Environment variable placeholders
├── .gitignore
├── Dockerfile                 # Multi-stage Maven + Temurin 21 JRE build
├── docker-compose.yml         # Local PostgreSQL 16 service
├── pom.xml
├── render.yaml                # Render Web Service + Managed PostgreSQL blueprint
├── README.md
└── src/
    ├── main/
    │   ├── java/com/cryptoviz/portfolio/
    │   │   ├── config/          # SecurityConfig (BCrypt, CSRF, Session), RestClientConfig
    │   │   ├── controller/      # Auth, Market, Transaction, Portfolio, Watchlist REST APIs
    │   │   ├── dto/             # Validated request & BigDecimal response records
    │   │   ├── entity/          # User, CryptoAsset, Transaction, WatchlistItem, PriceCache
    │   │   ├── exception/       # GlobalExceptionHandler & domain exceptions
    │   │   ├── repository/      # Spring Data JPA repositories
    │   │   ├── security/        # CustomUserDetailsService, UserPrincipal, SecurityUtils
    │   │   └── service/         # WeightedAveragePnlCalculator, CoinGeckoService, Portfolio, etc.
    │   └── resources/
    │       ├── application.yml
    │       ├── application-prod.yml
    │       ├── .env.example
    │       ├── db/migration/V1__init.sql
    │       └── static/          # HTML pages, CSS stylesheets, and ES module JS frontend
    └── test/
        ├── java/com/cryptoviz/portfolio/
        │   ├── controller/PortfolioIntegrationTest.java
        │   └── service/         # WeightedAveragePnlCalculatorTest, TransactionServiceTest, AuthServiceTest, CoinGeckoServiceTest
        └── resources/application-test.yml
```

---

## Setup Instructions

### Prerequisites
- **Java 21 LTS** (or Java 17+ if `<java.version>` is adjusted in `pom.xml`)
- **Apache Maven 3.9+**
- **PostgreSQL 15+** (local installation or Docker)

### 1. Create the PostgreSQL Database
```sql
CREATE DATABASE crypto_portfolio;
```

### 2. Configure Environment Variables
Copy `src/main/resources/.env.example` or export the following variables in your shell before running the application:

| Variable | Description | Example |
| :--- | :--- | :--- |
| `SPRING_DATASOURCE_URL` | PostgreSQL JDBC URL | `jdbc:postgresql://localhost:5432/crypto_portfolio` |
| `SPRING_DATASOURCE_USERNAME` | PostgreSQL username | `postgres` |
| `SPRING_DATASOURCE_PASSWORD` | PostgreSQL password | `your_secure_password` |
| `COINGECKO_API_KEY` | Optional CoinGecko Demo API key | *(leave blank for public tier)* |
| `PORT` | HTTP server port | `8080` |

> [!NOTE]
> Credentials and API keys are never hardcoded in source files or exposed to frontend JavaScript.

### 3. Build, Test & Run
```bash
# Run all unit and integration tests (uses H2 PostgreSQL mode via test profile)
mvn clean test

# Package the executable JAR
mvn clean package

# Run the application
mvn spring-boot:run
```

Once running, open **`http://localhost:8080/register.html`** (or `http://localhost:8080/market.html` to browse live INR market prices first).

---

## Weighted-Average Cost Basis Methodology

All financial math uses `java.math.BigDecimal` (`RoundingMode.HALF_UP`):

- **On `BUY(q, p, fee)`**:
  - `totalCostBasis = totalCostBasis + (q × p) + fee`
  - `heldQuantity = heldQuantity + q`
- **On `SELL(q, p, fee)`** (only permitted when `q <= heldQuantity` chronologically):
  - `avgUnitCost = totalCostBasis / heldQuantity`
  - `costOfSold = (q == heldQuantity) ? totalCostBasis : round(avgUnitCost × q)`
  - `realisedPnl += ((q × p) - fee) - costOfSold`
  - `heldQuantity -= q`, `totalCostBasis -= costOfSold`
- **Valuation & Unrealised P/L**:
  - `currentValue = heldQuantity × livePriceInr`
  - `unrealisedPnl = currentValue - totalCostBasis`
  - `returnPct = (unrealisedPnl / totalCostBasis) × 100`

---

## REST API Documentation

### Authentication (`/api/auth`)
| Method | Endpoint | Auth | Description |
| :--- | :--- | :--- | :--- |
| `POST` | `/api/auth/register` | Public | Register a new user (`username`, `email`, `password`) and start session |
| `POST` | `/api/auth/login` | Public | Authenticate with `usernameOrEmail` & `password` |
| `POST` | `/api/auth/logout` | Public | Invalidate current HTTP session |
| `GET` | `/api/auth/me` | Required | Return current authenticated user profile (`401` if unauthenticated) |

### Market Data (`/api/market`)
| Method | Endpoint | Auth | Description |
| :--- | :--- | :--- | :--- |
| `GET` | `/api/market/coins?query=` | Public | List/search coins with live or cached INR prices, market cap & 24h change |
| `GET` | `/api/market/prices?ids=bitcoin,ethereum` | Public | Fetch INR quotes for specific CoinGecko IDs |
| `GET` | `/api/market/coins/{coinId}/chart?days=30` | Public | Historical INR price series for charting |
| `POST` | `/api/market/refresh` | Public | Evict cache & refresh quotes (protected by `15s` cooldown) |

### Transactions (`/api/transactions`)
| Method | Endpoint | Auth | Description |
| :--- | :--- | :--- | :--- |
| `GET` | `/api/transactions?coinId=&txType=&search=` | Required | List current user's transactions |
| `POST` | `/api/transactions` | Required | Create a `BUY` or `SELL` transaction with chronological oversell check |
| `PUT` | `/api/transactions/{id}` | Required | Update user's own transaction (`404` if owned by another user) |
| `DELETE` | `/api/transactions/{id}` | Required | Delete user's own transaction (blocked with `400` if it invalidates a later `SELL`) |

**Sample `POST /api/transactions` Body:**
```json
{
  "coinId": "bitcoin",
  "txType": "BUY",
  "quantity": 0.25,
  "pricePerUnitInr": 6250000,
  "feeInr": 750,
  "executedAt": "2026-12-01T10:30:00Z",
  "notes": "Long-term BTC tranche"
}
```

### Portfolio & Analytics (`/api/portfolio`)
| Method | Endpoint | Auth | Description |
| :--- | :--- | :--- | :--- |
| `GET` | `/api/portfolio/summary` | Required | Total balance, invested cost, unrealised/realised P/L, return %, and holdings |
| `GET` | `/api/portfolio/holdings` | Required | Active & closed asset holdings summary |
| `GET` | `/api/portfolio/holdings/{coinId}?days=30` | Required | Asset-level metrics, historical INR chart, and asset transactions |
| `GET` | `/api/portfolio/pnl/history?days=30` | Required | Portfolio valuation vs. invested capital time series |

### Watchlist (`/api/watchlist`) & Health
| Method | Endpoint | Auth | Description |
| :--- | :--- | :--- | :--- |
| `GET` | `/api/watchlist` | Required | List user's watchlisted coins with live INR prices and targets |
| `POST` | `/api/watchlist/{coinId}` | Required | Toggle coin in/out of watchlist |
| `PUT` | `/api/watchlist/{coinId}/alert` | Required | Set `targetPriceInr` and `alertCondition` (`ABOVE` / `BELOW`) |
| `DELETE` | `/api/watchlist/{coinId}` | Required | Remove coin from watchlist |
| `GET` | `/actuator/health` | Public | Application health endpoint |

---

### Option B: Local PostgreSQL via Docker Compose
```bash
cp .env.example .env
# Edit .env with your chosen local database credentials
docker compose up -d
```

---

## Deployment (Docker + Render + Managed PostgreSQL)

1. Push the repository to GitHub (`.github/workflows/ci.yml` automatically runs `mvn clean test` and packages the JAR).
2. In **Render**, create a **Blueprint** pointing to your repository (uses `render.yaml`) or manually provision:
   - **Managed PostgreSQL** (`crypto-portfolio-db`)
   - **Docker Web Service** pointing to `Dockerfile` with health check `/actuator/health` and `SPRING_PROFILES_ACTIVE=prod`.
3. Verify `COINGECKO_API_KEY` (optional) is set in Render's Environment tab. Never commit `.env` files or real credentials.

---

## Screenshots

> Add your captured UI screenshots under `docs/screenshots/` and update the links below.

| Screen | Preview |
| :--- | :--- |
| **Portfolio Dashboard** | `![Dashboard Overview](docs/screenshots/dashboard.png)` |
| **Cryptocurrency Market (INR)** | `![Market Feed](docs/screenshots/market.png)` |
| **Transactions Ledger** | `![Transactions Ledger](docs/screenshots/transactions.png)` |
| **Analytics & P/L Breakdown** | `![Analytics Charts](docs/screenshots/analytics.png)` |
| **Watchlist & Price Alerts** | `![Watchlist](docs/screenshots/watchlist.png)` |
| **Login & Registration** | `![Authentication](docs/screenshots/auth.png)` |
