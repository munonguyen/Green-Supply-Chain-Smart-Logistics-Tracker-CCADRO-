> **Current integrated source:** use `codex/integrate-all-branches` and the domain portals under `frontend/src/systems/*`. This branch reconciles all 53 captured remote branch tips and contains the security, payment and operational remedies. `develop` supplied the portal baseline; `main` is the older monolith snapshot. See [branch integration and verification](docs/integration/BRANCH_INTEGRATION.md) and run `python3 scripts/verify-branch-integration.py` on the integration checkout.


Cơ sở dữ liệu quan hệ hiện dùng **MySQL 8.4 LTS**. Xem [cách cài mới, chuyển dữ liệu và quay lui có đối soát](docs/MYSQL_MIGRATION.md) và [luồng thanh toán, Kafka, health/metrics/traces](docs/PAYMENT_OBSERVABILITY.md). PostgreSQL migrations được giữ làm lịch sử; startup dùng `backend/db/mysql`.

Tài liệu hiện hành: [flow theo vai trò](docs/workflows/verified-operations.md), [các biện pháp bảo vệ và giới hạn](docs/security/REMEDIATION.md), [kết quả kiểm thử](docs/security/VERIFICATION.md), [triển khai HTTPS bằng Compose](docs/deployment/production.md) và [thu thập, kiểm chứng CO₂](docs/energy/FUEL-AND-CO2-VALIDATION.md). Các phần hướng dẫn monolith bên dưới được giữ làm tài liệu lịch sử; dùng `scripts/dev-start.sh` hoặc hướng dẫn Compose mới cho bố cục dịch vụ hiện tại.

# Verdant

Verdant is the product name for the Verdant Freight logistics platform.

### Mở Verdant trên laptop và điện thoại

- Khi phát triển trên mạng LAN, đặt `FRONTEND_HOST=0.0.0.0` trong tệp `.env` tại thư mục gốc, chạy `scripts/dev-start.sh` và mở `http://<IP-LAN-của-máy-chạy-Verdant>:5173` từ thiết bị cùng mạng. Để trống `VITE_API_URL` để trình duyệt gửi yêu cầu đến cùng địa chỉ với giao diện. Thêm chính origin vừa mở (gồm giao thức, IP và cổng) vào `CCADRO_CORS_ALLOWED_ORIGINS` trước khi khởi động các dịch vụ. Vite chuyển tiếp yêu cầu API và WebSocket qua `API_GATEWAY_URL`.
- Bản Docker của frontend dùng Nginx. Đặt `API_GATEWAY_URL` khi chạy container nếu gateway trong mạng Docker có địa chỉ khác `http://api-gateway:8888`. Thêm origin công khai của frontend vào cùng danh sách CORS của gateway và các dịch vụ. Đặt HTTPS ở điểm truy cập của người dùng để dùng định vị và camera trên điện thoại.
- Nếu triển khai frontend tĩnh trên tên miền riêng, đặt `VITE_API_URL` thành URL công khai của gateway khi build và cấu hình `CCADRO_CORS_ALLOWED_ORIGINS` với origin của frontend.

Phân trang và độ trễ: [API, phạm vi áp dụng và kết quả đo QA](docs/performance/pagination.md).

Hạ tầng: [Eureka theo dõi từng service](docs/EUREKA_MONITORING.md). Quy ước backend: [MapStruct theo từng service](docs/MAPSTRUCT_BACKEND.md).


CCADRO is an academic MVP implementing an end-to-end **Modular Monolith** for green logistics optimization, multi-criteria route planning, real-time GPS deviation alerting, dynamic incident rerouting, and authoritative GLEC v3 carbon accounting.

## MongoDB Chat Service

Chat mới dùng MongoDB qua Gateway, hỗ trợ DM/nhóm, lịch sử, read receipts, reactions và pin/mute. GPS và nghiệp vụ khác vẫn dùng MySQL 8.4 Spatial. Xem [hướng dẫn chạy, API và cutover chat cũ](docs/CHAT_SERVICE_MONGODB.md). Tài liệu monolith bên dưới là mô tả cũ; cấu hình khởi động hiện có trong `scripts/dev-start.sh`.

---

## ⚡ 5-Minute Quick Start

No local MySQL or Redis installation is required. Everything runs seamlessly in Docker.

### 1. Clone & Bootstrap

```bash
git clone https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-.git
cd Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-

# Copy environment template
cp .env.example .env

# Run one-command automated setup
make setup
```

### 2. Start Application Services

```bash
make start
```

### 3. Verify System Capabilities

```bash
make smoke
```

---

## 🌐 Local Endpoints

| Component | URL | Description |
|---|---|---|
| **Frontend Web Console** | [http://localhost:5173](http://localhost:5173) | Interactive Leaflet tracking & dispatch console |
| **Backend REST API** | [http://localhost:8080](http://localhost:8080) | Spring Boot 3 modular monolith root |
| **Swagger / OpenAPI** | [http://localhost:8080/swagger-ui.html](http://localhost:8080/swagger-ui.html) | Interactive API documentation |
| **Spring Actuator** | [http://localhost:8080/actuator/health](http://localhost:8080/actuator/health) | System health & liveness status |
| **CCADRO Diagnostics** | [http://localhost:8080/api/v1/health](http://localhost:8080/api/v1/health) | MySQL version & active modules health |

---

## 🏗️ Repository Architecture

```text
CCADRO/
│
├── backend/                  # Java 17 + Spring Boot 3.3.4 (Modular Monolith)
│   ├── src/main/java/com/ccadro/
│   │   ├── shared/           # Cross-cutting: security, config, CORS, OpenAPI, errors
│   │   ├── asset/            # Fleet management: Vehicle (V001), Driver (D001)
│   │   ├── shipment/         # Consignments & spatial coordinates (SH001)
│   │   ├── routing/          # UC05 Green Multi-Criteria Routing & Adapters
│   │   ├── tracking/         # UC09/UC10 Real-time GPS stream, buffer deviations
│   │   ├── carbon/           # UC12/UC13 GLEC v3 carbon accounting & benchmarks
│   │   └── exception/        # Domain business rule exceptions
│   ├── src/main/resources/db/migration/  # Flyway SQL migrations (V001..V008)
│   └── pom.xml
│
├── frontend/                 # React 18 + Vite + Leaflet Maps
│   ├── src/
│   │   ├── components/map/   # MapView, RoutePolyline, VehicleMarker, DeviationMarker
│   │   ├── pages/            # Dashboard, Shipments, Planning, Tracking, Carbon
│   │   └── services/api.js   # REST API client
│   └── package.json
│
├── infrastructure/
│   ├── docker/               # docker-compose.yml (MySQL 8.4 Spatial + Redis)
│   └── postgres/init/        # 01-init-postgis.sh
│
├── tools/
│   └── gps-simulator/        # simulate.py (normal, deviation, traffic)
│
├── scripts/
│   ├── setup.sh              # One-command bootstrap
│   ├── dev-start.sh          # Background service runner with health wait
│   ├── dev-stop.sh           # Clean shutdown script
│   ├── reset-db.sh           # Clean schema reset & Flyway re-migration
│   ├── seed-data.sh          # Baseline demo entity seeder
│   ├── smoke-test.sh         # End-to-end verification suite
│   └── simulate-trip.sh      # GPS simulator runner
│
├── docs/
│   └── requirements/core/    # Core specifications (UC05, UC09, UC10, UC12, UC13)
│
├── Makefile                  # Standardized team build commands
├── AGENTS.md                 # Rules & architectural boundaries for AI agents
├── .env.example              # Development environment defaults
└── README.md
```

---

## 🛠️ Developer Command Reference

| Command | Action |
|---|---|
| `make setup` | Starts Docker containers, runs DB migrations, installs npm packages |
| `make start` | Starts backend and frontend in background and monitors health |
| `make stop` | Shuts down backend and frontend dev processes |
| `make test` | Runs backend unit/integration tests and frontend vitest suite |
| `make seed` | Populates demo entities (`V001`, `D001`, `SH001`, `EF001`) |
| `make reset-db` | Drops schema and reapplies all Flyway migrations |
| `make smoke` | Runs comprehensive 8-step smoke test |
| `make simulate-normal` | Simulates on-route GPS telemetry (A -> B -> C -> D) |
| `make simulate-deviation` | Simulates 300m off-route GPS deviation triggering UC09 RED alert |
| `make simulate-traffic` | Simulates traffic congestion / road closure triggering UC10 |

---

## 🛰️ GPS Simulator Usage

You can feed real-time GPS telemetry into CCADRO to trigger monitoring events:

```bash
# Normal trip along Cat Lai Port -> VSIP 1 corridor
./scripts/simulate-trip.sh normal

# 300m off-path deviation (triggers UC09 RED alert)
./scripts/simulate-trip.sh deviation

# Traffic gridlock / road closure (triggers UC10 reroute proposal)
./scripts/simulate-trip.sh traffic
```

---

## 🛡️ AI Agent Guidelines

See [AGENTS.md](AGENTS.md) for architectural invariants, package visibility boundaries, and business rules enforced by Spring Modulith and ArchUnit.
