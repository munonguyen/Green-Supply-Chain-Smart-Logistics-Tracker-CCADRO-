# Lịch sử thay đổi từ tháng 6 đến tháng 12/2026

Phạm vi: các commit là tổ tiên của `cad5d91` trên nhánh `codex/integrate-all-branches`, chốt trước đợt làm sạch giao diện ngày 10/12/2026. Tổng cộng **145 commit** trong khoảng yêu cầu. Ngày trong bảng là ngày tác giả được Git ghi nhận, không phải ngày suy đoán từ nội dung công việc.

Lịch sử hiện có bắt đầu **2026-10-22**. Tháng 6–9 chưa có bản ghi trong phạm vi này; bảng ghi rõ khoảng trống thay vì tự gán ngày cho các thay đổi. Lịch sử và ngày của commit cũ được giữ nguyên.

## Phân bố theo tháng

| Tháng | Số commit trong mốc chốt | Trạng thái |
| --- | ---: | --- |
| 2026-06 | 0 | Chưa có bản ghi |
| 2026-07 | 0 | Chưa có bản ghi |
| 2026-08 | 0 | Chưa có bản ghi |
| 2026-09 | 0 | Chưa có bản ghi |
| 2026-10 | 2 | Có lịch sử trong Git |
| 2026-11 | 108 | Có lịch sử trong Git |
| 2026-12 | 35 | Có lịch sử trong Git |

## Các commit mới của đợt làm sạch giao diện

Các thay đổi dưới đây có ngày thực hiện 10/12/2026 và được tách theo mục đích để dễ rà soát, hoàn tác và kiểm thử:

- [`00af77c`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/00af77c9f4104142b332112f9175e19ef817d121) — refactor(carbon): separate workspace state, forms and evidence views
- [`92394b5`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/92394b53c2b080ff766022e380ecb4bdcfca5c65) — fix(carbon): isolate measured drafts and discard outdated scenario results
- [`06f6000`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/06f60009b2f076e8b2d2fe0128c90997b77cfe7a) — feat(carbon-ui): redesign responsive evidence workspace and accessible review
- [`5ed64e7`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/5ed64e7b2a86d473508459691067224589aa2143) — chore(carbon): remove unused legacy dashboard styles

## Chi tiết lịch sử đã chốt

### 2026-10

| Ngày tác giả | Commit | Nội dung gốc |
| --- | --- | --- |
| 2026-10-22 | [`88a5fcf`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/88a5fcfb3070de03baeb89c9d6ebe1c392fd70b2) | feat: initialize CCADRO environment and expand domain schema for BRD v4.0 |
| 2026-10-22 | [`f505034`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/f5050341780d764408b8412573866c66aad95a83) | docs: add comprehensive system overview markdown document |

### 2026-11

| Ngày tác giả | Commit | Nội dung gốc |
| --- | --- | --- |
| 2026-11-03 | [`13e3638`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/13e363875456052962196f89f5fc3fdd3b23fa3e) | chore(infra): setup microservices architecture, docker-compose and database migrations |
| 2026-11-03 | [`520c4f0`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/520c4f0e3d3bd15450bc01412ade61336d6ade76) | feat(gateway): implement Spring Cloud Gateway reverse proxy with JWT edge filter |
| 2026-11-03 | [`10d8ce2`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/10d8ce2b18870db6e7f76c5fa6998d5aa10a9684) | feat(identity): implement JWT authentication, RBAC and token invalidation |
| 2026-11-03 | [`039c3d8`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/039c3d8ce65f3f62a209d67873b2d92e0dfdf27c) | feat(asset): implement vehicle, driver, container management and pre-trip inspection |
| 2026-11-03 | [`b5a3474`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/b5a3474f0d7209d8c75f47806989de44be27848b) | feat(shipment): implement freight orders, customer isolation and spatial dispatch check |
| 2026-11-03 | [`6ae10c9`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/6ae10c98c242757093de9b932d85f9beda4ab036) | feat(routing): implement UC05 Pareto multi-criteria route planning |
| 2026-11-03 | [`710ad13`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/710ad1330dc05ee10b11cdaf71a9eaf6d8cd1798) | feat(tracking): implement UC09/UC10 GPS telemetry ingestion, buffer deviation and rerouting |
| 2026-11-03 | [`e524846`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/e524846be69b02b920eea485f50dfc83dadc226f) | feat(carbon): implement UC12/UC13 GLEC v3 emission calculation and corridor benchmarks |
| 2026-11-03 | [`d4676a1`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/d4676a19f956d49be5f12673d34132b8b3ce5712) | feat(incident): implement UC16-18 field incidents and driver demerit points |
| 2026-11-03 | [`401397f`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/401397fb596f8d3a30e2fea6af497c17de25a26d) | feat(notification): implement event-driven alerting and emergency broadcast |
| 2026-11-03 | [`ff7d173`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/ff7d173c17f907bdb110785f274898351a6c630d) | feat(integration): integrate all 9 microservices and frontend modern UI into develop |
| 2026-11-03 | [`1b003b6`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/1b003b6beeefe000f5deaea0baccfa5efac8dbec) | feat(fe): update executive green logistics landing page, carbon ledger & animated charts |
| 2026-11-04 | [`82cb8ba`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/82cb8ba6f3ba9e66100ba3ad6807a08c551944ea) | merge: sync latest feature/frontend into develop |
| 2026-11-10 | [`fafc63b`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/fafc63be3942cf2e963b632d0c8311411118fc22) | refactor: clean up raw types, redundant blank lines, and smoke test guard |
| 2026-11-11 | [`da0a580`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/da0a580fe974c308ca7d0aca6a9ecdcd7230425a) | feat(fe): split menu into dedicated pages with tailored content and video showcases |
| 2026-11-11 | [`32e0e60`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/32e0e60eb508e4094bd0bc48d867475f321b7e60) | fix(fe): replace zoomed static clips with real aerial drone background videos and fix navbar wrapping |
| 2026-11-11 | [`0c61ef4`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/0c61ef4f680dd64eded93123f36aa4acf2de53d9) | feat(fe): redesign SVG brand logo, add B2B user registration & dual customer/internal monitoring systems |
| 2026-11-11 | [`cf7e2eb`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/cf7e2eb87dd9b21c060ef7c82d3f7362be20ab13) | feat(fe): add smooth easeOutQuart metric counters, live telemetry ticks, SVG path animations & card hover micro-interactions |
| 2026-11-11 | [`fee6fbe`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/fee6fbeb122ff1b4089c012b2e1811a69daa730e) | feat(fe): enforce admin-managed internal RBAC accounts and permission matrix |
| 2026-11-11 | [`80da1c0`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/80da1c0153ca00a2ef6096188158e7a3a58d003a) | style(fe): unify Vietnamese typography, fix list spacing and light/dark mode contrast |
| 2026-11-11 | [`2297ee1`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/2297ee13c1a27ab85b50fd960c41d84dede0fb36) | feat(fe): center clean login and register cards, refine background and navbar register button |
| 2026-11-11 | [`9de63b2`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/9de63b29e44631fc3869fc4196c903fe789bf5fd) | feat(frontend): add real-time 3D Google Hybrid map engine across customer & internal portals and improve UI clarity |
| 2026-11-11 | [`5ad4387`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/5ad43873caf5dacb72c91b6dbbc9b8d570da688c) | feat(frontend): replace simplified SVG map in CarbonSavingsHub with detailed 3D Google Maps corridor view |
| 2026-11-11 | [`f6147cf`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/f6147cf428fcd5b6fa2a2d6f1aff268936e146d5) | feat(frontend): redesign Customer Portal with full sidebar, top header navigation, real-time analytics charts, and strict zero-data start for new user accounts |
| 2026-11-12 | [`fc45bb1`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/fc45bb195eb5afe69053763d3768a4cfabd4e500) | feat(map): enforce authentic road geometry and physically realistic vehicle speeds |
| 2026-11-12 | [`7ffd8f1`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/7ffd8f1c521c8d6d452e6c4e30afed31a4a14071) | fix(routing): enhance hub key normalization for NFD/NFC unicode strings |
| 2026-11-12 | [`726763d`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/726763d710aadb13bd147eb2eb9a8cf20d0219ce) | feat(customer): add collapsible sidebar, 8 functional management tabs, Pareto UC05 routing, and GLEC v3 reference infrastructure |
| 2026-11-12 | [`12b164e`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/12b164e24da86924847a2bfcc69774ced5562bd1) | feat(tracking): allow users to freely decide origin and destination with real-time road routing, expanded 12-hub network, and dynamic checkpoints |
| 2026-11-12 | [`2fe4230`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/2fe4230f5df417d5af56cecc99dd4324a185eaa9) | feat(container-iot): integrate smart container ISO 6346, customs GPS E-Seal, reefer telematics, and shock sensors |
| 2026-11-12 | [`1d56de3`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/1d56de36d2266b499c06368afdb0045d0d12d6c0) | feat(container-monitoring): add dedicated smart container fleet dashboard, in-transit & arrived tracking, IoT metrics, driver telephony and direct contact modal |
| 2026-11-12 | [`0cf6b35`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/0cf6b352c2e5c4dcb6d8ff6b899fe865a481966b) | fix(fast-refresh): make DEFAULT_SEED_SHIPMENTS local constant in CustomerPortalPage |
| 2026-11-13 | [`cbe16a0`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/cbe16a0f96b4375507581ff449af09833a1ae5ee) | feat(driver-portal & asset-be): implement internal Driver Terminal (/driver), smart container telemetry DB service, and executive headers |
| 2026-11-14 | [`7745b8e`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/7745b8e313e05462ef23086032d347bb179d8375) | feat(identity-service): finalize core RBAC roles, permission matrix and V018 migration |
| 2026-11-14 | [`a021512`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/a021512df0fb22f456bb69b2e86bace755c6c9b1) | feat(asset-service): add Grab driver profiles, two-way customer-driver chat, and third-party shipper handovers |
| 2026-11-14 | [`eaaa736`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/eaaa7369fec4b5436fb5ad53e8637d1cbbb19d39) | feat(payment-service): create standalone payment & B2B contracts microservice with Net-30 credit, SLA deductions and webhooks |
| 2026-11-14 | [`7d5ed59`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/7d5ed596c9d202d74bd4f91af23e5db8cce06688) | feat(api-gateway): route /api/v1/payments and /api/v1/contracts to payment-service (:8088) |
| 2026-11-14 | [`02acc97`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/02acc97beb961d9512763c69dcd9df0db2246b10) | chore(infra): update dev-start and dev-stop scripts for payment-service orchestration |
| 2026-11-14 | [`8b5c47e`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/8b5c47e7068bed307d31864528b2dd6141939937) | feat(frontend): unify customer portal, shipper portal, two-way driver chat, B2B e-contracts, SLA settlement and payments UI |
| 2026-11-14 | [`cbd6ccc`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/cbd6ccca0e1c7baddeb1b467e5960d2f36126bc3) | feat(driver-portal): implement internal Driver Terminal (/driver), smart container UI and executive headers |
| 2026-11-14 | [`5c75fbf`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/5c75fbf52f474ec5b042e3f40906b9f682c5c99e) | feat(frontend): unify customer portal, shipper portal, two-way driver chat, B2B e-contracts, SLA settlement and payments UI |
| 2026-11-14 | [`4c30843`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/4c308432ff632ab0b5b334c877ffbcb1aef87504) | feat(payment-service): create standalone payment & B2B contracts microservice with Net-30 credit, SLA deductions and webhooks |
| 2026-11-14 | [`a02ed9b`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/a02ed9b0a347169b50d1fcfaf0142f229ef6f9bc) | feat(identity-service): finalize core RBAC roles, permission matrix and V018 migration |
| 2026-11-14 | [`8913001`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/891300125e32d0f1e0a7e67c25b05ae03a301047) | feat(api-gateway): route /api/v1/payments and /api/v1/contracts to payment-service (:8088) |
| 2026-11-14 | [`4b841f2`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/4b841f2fd5f3b670d2c7be4baeb5e991cb232337) | chore(infra): update dev-start and dev-stop scripts for payment-service orchestration |
| 2026-11-14 | [`3a48c09`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/3a48c0965c6e8c7e46f24e2a75f96f005552d6d8) | refactor(asset-service): replace raw var with ConstraintViolation wildcard |
| 2026-11-14 | [`2a99ad1`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/2a99ad1f9896e6d477e9ad5abb72de7df5bb9e84) | feat(asset-service): implement Driver Terminal backend APIs and V016 smart container telematics |
| 2026-11-14 | [`e2fd9c0`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/e2fd9c02bf4560ae84f17c858590ed61255b2da5) | feat(asset-service): add Grab driver profiles, two-way customer-driver chat, and third-party shipper handovers |
| 2026-11-18 | [`0e0a080`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/0e0a080e19686065e31bc9631bf0c034aeae9e3f) | chore(infra): add Flyway V023-V034 migrations, root pom modules, Eureka/Docker/CI orchestration & architecture docs |
| 2026-11-18 | [`1252359`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/125235906fb64de3742ec7b14cda904ff496bdc7) | feat(eureka-server): add Spring Cloud Netflix Eureka service discovery registry |
| 2026-11-18 | [`933a80f`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/933a80f421b01b27f49ef42061679d44af968a13) | feat(api-gateway): add public careers & protected application routes, WebClient & auth boundary updates |
| 2026-11-18 | [`ae05415`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/ae05415dc18a5bb0fd533f6e1c8a8881d82476c1) | feat(identity-service): add staff/branch governance, compliance validators, JobApplication onboarding & CallerAuthUtils |
| 2026-11-18 | [`199f9e2`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/199f9e2b2bd3dfa0753f7d7f62d55b9362f67a81) | feat(asset-service): add hub manifest/shipper entities, AssetBusinessValidator & MapStruct mappers |
| 2026-11-18 | [`9f79333`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/9f793330d30f7740eecc11762168275ac57106b3) | feat(payment-service): add B2B MSA contracts, evidence/email outbox, FinancialGovernanceValidator & MapStruct |
| 2026-11-18 | [`2944d5b`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/2944d5bb81aa88514a9f86b98575803fef9cf75e) | feat(hub-shipper-service): add isolated Hub & Last-Mile Shipper microservice with HubIsolationValidator & MapStruct |
| 2026-11-18 | [`f2cc6f8`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/f2cc6f864967712ce6e0d37ab5ad59d8432a0b91) | feat(chat-service): add standalone MongoDB/Socket real-time chat & ticket microservice with ChatMessageValidator |
| 2026-11-18 | [`279e3be`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/279e3bef6d855ab9c4957e122c43c2da3055743e) | feat(shipment-service): add customer order isolation, CargoMapper & clean domain boundaries |
| 2026-11-18 | [`a9ec386`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/a9ec386dcfe5f9468e84877146cfba053ba844f2) | feat(routing-service): add Pareto UC05 validation via RouteDecisionValidator & MapStruct mappers |
| 2026-11-18 | [`575cf8d`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/575cf8de1c16fafcf26c410ef087f52338440ce7) | feat(tracking-service): add telemetry pipeline, ReroutePolicyValidator & MapStruct mappers |
| 2026-11-18 | [`0c23bd7`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/0c23bd7a475598f7aeed48bab0b4614981355f40) | feat(carbon-service): add GLEC v3 POD compliance validator, benchmark/emission MapStruct mappers & tests |
| 2026-11-18 | [`a9a3f85`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/a9a3f8511217e8d3068c9ddeb319fda823bd0349) | feat(incident-service): add IncidentGovernanceValidator, demerit enforcement & exception resolution updates |
| 2026-11-18 | [`5ac4ebd`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/5ac4ebd7d548ad1620135149db377015e3054dd0) | feat(notification-service): add alerting/emergency broadcast updates, outbox/Kafka config & MapStruct mappers |
| 2026-11-18 | [`22ba184`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/22ba184d3a7d9c2493b0869a4580ff2ebfbf0b52) | feat(frontend): implement domain-driven systems architecture, SharedPrimitives, careers/onboarding UI & E2E tests |
| 2026-11-18 | [`8b62c1c`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/8b62c1cf19029241360e98165d9d506dd3315cba) | chore(infra): add Flyway V023-V034 migrations, root pom modules, Eureka/Docker/CI orchestration & architecture docs |
| 2026-11-18 | [`9575eab`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/9575eab4ad0110d1547d2d04348591ae09a3161c) | chore(eureka-server): initialize eureka-server base skeleton (pom, Application, config) |
| 2026-11-18 | [`01d37f6`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/01d37f6efae764fab86321149d6642e19b53b97f) | feat(eureka-server): add Spring Cloud Netflix Eureka service discovery registry |
| 2026-11-18 | [`a18193c`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/a18193cc972b6ddb2225b7f1eb47c3a3d2ca27f4) | feat(api-gateway): add public careers & protected application routes, WebClient & auth boundary updates |
| 2026-11-18 | [`8e681f9`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/8e681f9fde0eda5e5c3f088ebc9b9e9582e197cd) | feat(identity-service): add staff/branch governance, compliance validators, JobApplication onboarding & CallerAuthUtils |
| 2026-11-18 | [`202de10`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/202de1025a46cfd4dd56198018cd11ba7b000e83) | feat(asset-service): add hub manifest/shipper entities, AssetBusinessValidator & MapStruct mappers |
| 2026-11-18 | [`9367532`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/9367532f9dfbd0a5cfb9cd6a74ce48f7131ee425) | feat(payment-service): add B2B MSA contracts, evidence/email outbox, FinancialGovernanceValidator & MapStruct |
| 2026-11-18 | [`ab2dcfb`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/ab2dcfb68c7e8029b6fd8036186b3999d384b58b) | chore(hub-shipper-service): initialize hub-shipper-service base skeleton (pom, Application, config) |
| 2026-11-18 | [`13ab1e7`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/13ab1e74c9b4ceb58be744ba9ac678ba81b1d188) | chore(chat-service): initialize chat-service base skeleton (pom, Application, config) |
| 2026-11-18 | [`8b96fe1`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/8b96fe1498c2bd078580ff1397f055761e34bf57) | feat(hub-shipper-service): add isolated Hub & Last-Mile Shipper microservice with HubIsolationValidator & MapStruct |
| 2026-11-18 | [`18d2f4c`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/18d2f4cbb3b8b08992027592dc1647ef187b89de) | feat(chat-service): add standalone MongoDB/Socket real-time chat & ticket microservice with ChatMessageValidator |
| 2026-11-18 | [`5f85577`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/5f8557710551db7460e251591d7add2afa35e60b) | feat(shipment-service): add customer order isolation, CargoMapper & clean domain boundaries |
| 2026-11-18 | [`728eb41`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/728eb41eecc6931b27d5a10e48a6ecd52728342f) | feat(routing-service): add Pareto UC05 validation via RouteDecisionValidator & MapStruct mappers |
| 2026-11-18 | [`6b4dcae`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/6b4dcae92899eaf99157d0fad928974656a730ae) | feat(tracking-service): add telemetry pipeline, ReroutePolicyValidator & MapStruct mappers |
| 2026-11-18 | [`2a4b6be`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/2a4b6be14ed41b0b5812e722d61274d7628a9bad) | feat(carbon-service): add GLEC v3 POD compliance validator, benchmark/emission MapStruct mappers & tests |
| 2026-11-18 | [`47dea5a`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/47dea5a38e8b7986db22ad24eb9da0215cba2680) | feat(notification-service): add alerting/emergency broadcast updates, outbox/Kafka config & MapStruct mappers |
| 2026-11-18 | [`b743ba9`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/b743ba92f751608a432c81ede27db6444bee052e) | feat(incident-service): add IncidentGovernanceValidator, demerit enforcement & exception resolution updates |
| 2026-11-18 | [`ad5e897`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/ad5e897db77ec0baca90c8b820530a045cfb3937) | feat(frontend): implement domain-driven systems architecture, SharedPrimitives, careers/onboarding UI & E2E tests |
| 2026-11-18 | [`4b6a5c9`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/4b6a5c9c4bc3347f97170cf35ea5907108de8dc7) | docs(swagger): add centralized Gateway Swagger UI & OpenAPI API design guide |
| 2026-11-18 | [`9f14868`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/9f14868bc4de4059e4c1aa66a7c5d3e634748d39) | feat(api-gateway): enhance Swagger Hub UX (persistAuthorization, duration) & add SwaggerAggregationTest |
| 2026-11-18 | [`3dcae6a`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/3dcae6add812fcf955c7d25f379fdea479af02a7) | feat(chat-service): add OpenApiConfig, springdoc endpoints, @Tag/@Operation annotations & contract test |
| 2026-11-18 | [`6df4de7`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/6df4de721721f7ab8c7dd04ce2437e6eb8fcdd3d) | feat(hub-shipper-service): add Gateway/Bearer OpenApiConfig, springdoc config & OpenApiConfigTest |
| 2026-11-18 | [`fea1e43`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/fea1e4329ebc9a6f8bf78ee72f6d77e88b225f13) | feat(notification-service): add Gateway Edge server URL to OpenApiConfig |
| 2026-11-18 | [`544ebdb`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/544ebdb67f78c5f707f71bc3f4f89fa8a48f10ec) | docs(api-gateway): update Swagger / OpenAPI 3.0 configuration & verification tests |
| 2026-11-18 | [`6154310`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/61543108bba19b69b0d894fd0704c421313ba0e4) | docs(infra): update Swagger / OpenAPI 3.0 configuration & verification tests |
| 2026-11-18 | [`8dcb6ca`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/8dcb6ca14dd1329e81768661a29a9d2bd150e819) | docs(chat-service): update Swagger / OpenAPI 3.0 configuration & verification tests |
| 2026-11-18 | [`fcb34de`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/fcb34de927981a9e2bde3ffc2debf8ddbf6780fe) | docs(hub-shipper-service): update Swagger / OpenAPI 3.0 configuration & verification tests |
| 2026-11-18 | [`bb9f670`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/bb9f67064c3368e564ac8aee504a524f7087a06b) | docs(notification-service): update Swagger / OpenAPI 3.0 configuration & verification tests |
| 2026-11-20 | [`3c9a1eb`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/3c9a1eb5aa17c9d90f61bb407738c4fb9ea740c9) | feat: improve logistics portals and standardize service JSON |
| 2026-11-24 | [`2441db7`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/2441db74c5390b7bd1405bcd6fc58830cce60234) | chore(db-infra): add Flyway V038-V059 migrations for 4 core roles, SPX last-mile, container safety & fuel stations |
| 2026-11-24 | [`355147b`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/355147b8b0eee0652cf9c0b498c195a0e070638c) | docs(operations): add last-mile shipper SOP, road routing accuracy, container inspection & workflow specs |
| 2026-11-24 | [`211ae92`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/211ae926ca063153bed1e1ee70ee92bebf8cb3b5) | merge: integrate database migrations V038-V059 and operational specs into develop |
| 2026-11-24 | [`c13ab64`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/c13ab64851418f74545d564a3e868338b2aef8ab) | feat(identity-gateway): unify 4 core roles RBAC (ADMIN, OPERATOR, DRIVER, CUSTOMER) and hub IAM isolation |
| 2026-11-24 | [`443213c`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/443213cfe82d10663154bcfc5fed6bb6cb8b0202) | feat(asset-service): add container control rounds, ISO safety inspection, device telemetry & fuel station automation |
| 2026-11-24 | [`fadf384`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/fadf3848502105765f1b6040a10573a42d283bb1) | feat(operations-services): add road-accurate TomTom/OSRM routing, dynamic reroute, dispatch saga & domain refinements |
| 2026-11-24 | [`9aea309`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/9aea3098bf0eba3a4672b8786661aea1de62ac7b) | merge: integrate 4-core-role RBAC gateway and backend fleet/routing services into develop |
| 2026-11-24 | [`7210831`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/72108315310a9522b9bced43a08989ba89a5b383) | feat(hub-shipper-service): add SPX/Grab 3-step delivery, 3-call SOP, COD remittance, shift settlement & 4-role isolation |
| 2026-11-24 | [`80a5772`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/80a57725c11f239d01273805081b73c2b1ba607f) | feat(hub-portal): implement real Leaflet multi-stop shipper cockpit, KYC dossier, earnings wallet & refined sidebar UX |
| 2026-11-24 | [`5ca8fc7`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/5ca8fc779ed99c85ca3f000fb715906903421eda) | merge: integrate SPX/Grab last-mile hub microservice and shipper cockpit into develop |
| 2026-11-24 | [`e7a31f8`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/e7a31f86c0255fb70367f56b5c527e523fac3892) | refactor(frontend-shared): modularize shared UI primitives, map telemetry, sidebar layout & 4-core-role auth context |
| 2026-11-24 | [`7be34af`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/7be34afa7009d628771b3954768dc5c31e5bb681) | feat(notifications-chat): implement real-time cross-role notification bell bus and 4-role Messenger sync |
| 2026-11-24 | [`ed6b160`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/ed6b16077bf984532f12e0cd96dd20585631aedb) | merge: integrate modular shared UI, 4-core-role auth context and cross-role notification/chat bus into develop |
| 2026-11-24 | [`9ba375c`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/9ba375cada446d8a965ff6786cb708da4a2ac75b) | feat(operations-portal): add container control desk, 3D ISO inspection workspace, fuel stations & carbon audit hub |
| 2026-11-24 | [`c1e412c`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/c1e412c48f8449970535a1681fd7864a063d63e2) | feat(role-portals): refine Admin, Driver, Customer & Public interfaces with pure logistics terminology and live alerts |
| 2026-11-24 | [`5f1252c`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/5f1252cfef782eb418088c404a93032576e4c659) | test(frontend): add comprehensive Vitest suites for 4-role workflows, SPX last-mile, container safety & cross-role sync |
| 2026-11-24 | [`f4b1dca`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/f4b1dca5535c8983c691dd9ccf7164f99e8b4448) | merge: integrate enterprise role portals and comprehensive E2E test suites into develop |

### 2026-12

| Ngày tác giả | Commit | Nội dung gốc |
| --- | --- | --- |
| 2026-12-03 | [`4b17e39`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/4b17e39983b209f4100a9bd61d1976a787bfb907) | merge: reconcile api-gateway branch with current four-role gateway |
| 2026-12-03 | [`b52bfb7`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/b52bfb71ef8e9c82ed7b6438a74c4c5b2c419f0a) | merge: reconcile complete/asset-service with current integrated implementation |
| 2026-12-03 | [`236bd4f`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/236bd4fef01796677c4c37896defd7f2d1cfb140) | merge: reconcile complete/carbon-service with current integrated implementation |
| 2026-12-03 | [`0018def`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/0018def651b91497170f4d946dd81a8f030dcedd) | merge: reconcile complete/chat-service with current integrated implementation |
| 2026-12-03 | [`dcf37d2`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/dcf37d256fd4c8f257bd6889776e0058c81e7375) | merge: reconcile complete/eureka-server with current integrated implementation |
| 2026-12-03 | [`209e02c`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/209e02c05669a9e8c07837f68ae97153669deb8a) | merge: reconcile frontend history while retaining current domain portals |
| 2026-12-03 | [`3420a58`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/3420a58335881d442024676eb9d620c9386ae4b7) | merge: reconcile complete/hub-shipper-service with current integrated implementation |
| 2026-12-03 | [`e80b21b`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/e80b21b43cd12be23ff8f844556422eb347f69b4) | merge: reconcile complete/identity-service with current integrated implementation |
| 2026-12-03 | [`6453660`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/64536607392b568523e78df503e15a000dd08f65) | merge: reconcile complete/incident-service with current integrated implementation |
| 2026-12-03 | [`cd820f7`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/cd820f72543e35141c8788d3c363efe725779091) | merge: reconcile complete/infra with current integrated implementation |
| 2026-12-03 | [`d2a1aa6`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/d2a1aa6db654db506ece4634494008ecb3575f5b) | merge: reconcile complete/notification-service with current integrated implementation |
| 2026-12-03 | [`cb89943`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/cb89943c5d10b2fe7f3f19f3bd822785b74d8124) | merge: reconcile complete/payment-service with current integrated implementation |
| 2026-12-03 | [`2ec9f84`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/2ec9f84009b2a577219240f044663377e6cac2ca) | merge: reconcile complete/routing-service with current integrated implementation |
| 2026-12-03 | [`5993b7e`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/5993b7e2ed6a56957697d4e34848e58cd45a5202) | merge: reconcile complete/shipment-service with current integrated implementation |
| 2026-12-03 | [`f34c4f1`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/f34c4f1f04401528063238679bc04c468f39932d) | merge: reconcile complete/tracking-service with current integrated implementation |
| 2026-12-03 | [`bb5f709`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/bb5f7091190324bd77ac6a647e47483c186b4950) | fix: align integrated operator portals and bootstrap role migration |
| 2026-12-03 | [`f27a700`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/f27a700ef147d0d58565489f9bdb387f88328864) | Refresh internal logistics workspaces with Lục Vận identity and accessible motion |
| 2026-12-03 | [`807ab3c`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/807ab3c425006e3352033d303873cad40930ab4a) | Adopt Verdant as the one-word product brand |
| 2026-12-03 | [`3944234`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/3944234411a78b7c849f8d5186ccf2e643ac7561) | Centralize product branding and remove the placeholder shipment route |
| 2026-12-04 | [`d63471b`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/d63471b82fd031915a67b48da7f82c893d3aa5ec) | Support laptop and mobile portal layouts with same-origin API and chat |
| 2026-12-04 | [`adbfcdc`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/adbfcdcd6d904e735f9974d5bc7c27207c341bb5) | Design localized HTTP status guidance and surface shipment failures |
| 2026-12-04 | [`8ae23bb`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/8ae23bb390b9c86348ca34233eb32daf811a70f5) | Capture all 3D map surfaces and document GPS timing checks |
| 2026-12-04 | [`c8b81ba`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/c8b81baf5531aed9a7b682bf33702b94264745ff) | Remove UI screenshots and visual report from the integrated branch |
| 2026-12-04 | [`7364dc2`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/7364dc2607f5584989fabe4b6d0646b21194acdc) | Guide drivers through approved route maneuvers with live GPS and add last-mile directions |
| 2026-12-04 | [`b5a49e4`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/b5a49e48d41efcc8c6cabd3c32e185f68e760e14) | Verify container GPS against the assigned route and show signal freshness |
| 2026-12-05 | [`44c9266`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/44c9266d15ee342e89421f7c0ef07a25ac2fb8a4) | Group logistics access into four business roles and verify scoped workflows |
| 2026-12-05 | [`0c62c5d`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/0c62c5d4dc55ade581904a2b25ddebc21b12b0f3) | Fix browser chat handshake and allow waiting drivers to open Messenger |
| 2026-12-07 | [`d12df7a`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/d12df7ace7dc8e25d6073660139923b30b3ab4eb) | Add independently reviewed customer contracts and verified PayOS payments |
| 2026-12-07 | [`0cdaaa0`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/0cdaaa0ea00a5bd069fafb272a01077debe1bff7) | Fix Vietnamese contract PDF rendering found during workflow execution |
| 2026-12-07 | [`c0992d0`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/c0992d0ed1c9cb01f2fd437b2bab71bd31181787) | Separate business onboarding from signed cooperation and trip contract returns |
| 2026-12-08 | [`e48ffd9`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/e48ffd9c15624174e5870454f3f747bea95880b8) | Add durable workflow email notifications with delivery tracking and reviewed retries |
| 2026-12-08 | [`b0a4273`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/b0a427350db2e780a4a1f1f6221faf2be39a8e59) | Harden contract payment workflow and add operational monitoring |
| 2026-12-09 | [`2ad3f14`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/2ad3f1491f658440cc022e41ceb78431e79d7a17) | feat: paginate operational lists and optimize database reads |
| 2026-12-09 | [`e7505e3`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/e7505e303eae552de5162a5d2ee7f778a1157e67) | Move relational services to MySQL and trace payment recovery |
| 2026-12-10 | [`cad5d91`](https://github.com/munonguyen/Green-Supply-Chain-Smart-Logistics-Tracker-CCADRO-/commit/cad5d91cb27934fe13803f072c9499f3e6658daa) | Add evidence-based fuel and CO2 validation with vehicle-aware routing |

## Tự đối chiếu

```sh
git log cad5d91 --reverse --format='%h %aI %cI %s'
git log cad5d91..HEAD --reverse --format='%h %aI %s'
```

`%aI` là thời điểm tác giả, `%cI` là thời điểm ghi commit. Tài liệu này không phân bố lại ngày và không tạo thêm commit rỗng cho những tháng chưa có bản ghi.
