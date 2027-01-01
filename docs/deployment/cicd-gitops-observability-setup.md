# Hướng dẫn hoàn thiện CI/CD + GitOps + Monitoring (chuẩn Hình 1.2)

Tài liệu này mô tả luồng CI/CD + GitOps + Observability hoàn chỉnh đã được thiết lập cho dự án **CCADRO / Logivern** trên nhánh chính `release/platform-integration`.

## Sơ đồ luồng thực tế

```text
Dev push lên nhánh dev / mở PR vào release/platform-integration
  └─► GitHub Actions CI (.github/workflows/ci.yml)
        ├─► HTTPS and Private Endpoint Boundary
        ├─► Backend Compile & Test  ──► SonarCloud (ccadro-backend)
        └─► Frontend Lint/Test/Build ─► SonarCloud (ccadro-frontend)
              │
              ├── Quality Gate FAILED (X) ─► Branch Protection khóa nút Merge
              └── Quality Gate PASSED (✓) ─► Merge vào release/platform-integration
                                                │
                                                ▼
                                  GitHub Actions CD (.github/workflows/cd.yml)
                                    ├─► Build Docker Image (10 services + frontend)
                                    ├─► Trivy Scan lỗ hổng (CRITICAL/HIGH)
                                    ├─► Push Docker Hub (<user>/ccadro-<service>:<sha7> & :latest)
                                    └─► Commit tag mới lên nhánh gitops/manifests
                                                │
                                                ▼
                                  ArgoCD (infra/argocd/*.yaml) tự sync
                                    ├─► logivern-microservices (theo dõi gitops/manifests → infra/k8s/pods)
                                    └─► logivern-monitoring (theo dõi release/platform-integration → infra/k8s/monitoring)
                                                │
                                                ▼
                                  K3s Pods (/actuator/prometheus) ──► Prometheus (:30900) ──► Grafana (:30300)
```

---

## Bước 1: Tạo Docker Hub Access Token & thêm 2 Secrets trên GitHub

1. Đăng nhập **https://hub.docker.com** → **Account Settings → Personal access tokens → Generate new token** (quyền `Read & Write`).
2. Vào GitHub repo → **Settings → Secrets and variables → Actions → New repository secret**:
   - `DOCKERHUB_USERNAME`: tên tài khoản Docker Hub của bạn
   - `DOCKERHUB_TOKEN`: token vừa tạo
3. *(Tùy chọn)* Nếu muốn CD **chặn hẳn push** khi Trivy phát hiện lỗ hổng `HIGH`/`CRITICAL` có bản vá, thêm GitHub Actions Variable `TRIVY_FAIL_ON_VULN` = `true` (mặc định là `false` để xuất báo cáo ở Summary + Artifact trước).

---

## Bước 2: Đổi Main Branch trên SonarCloud

Trên SonarCloud, mở cả 2 project `ccadro-backend` và `ccadro-frontend`:
- **Administration → Branches & Pull Requests** → đổi Main Branch từ `main` sang **`release/platform-integration`**.
- Sau khi merge PR #20 vào `release/platform-integration`, CI sẽ quét nhánh này và toàn bộ trang **Overview** của SonarCloud sẽ hiển thị đầy đủ số liệu.

---

## Bước 3: Merge PR #20 để kích hoạt luồng CD đầu tiên

1. Sau khi đã thêm 2 secret `DOCKERHUB_USERNAME` và `DOCKERHUB_TOKEN`, bấm **Merge pull request** ở **PR #20** (`dev` → `release/platform-integration`).
2. Vào tab **Actions** kiểm tra workflow **CCADRO Continuous Deployment (Docker Hub + Trivy + GitOps)**:
   - Xem báo cáo **Trivy Scan Summary** ngay trong Summary của run hoặc tải Artifact `trivy-backend-reports` / `trivy-frontend-report`.
   - Kiểm tra image mới `<DOCKERHUB_USERNAME>/ccadro-*:<sha7>` trên Docker Hub.
   - Kiểm tra nhánh tự động **`gitops/manifests`** trên GitHub đã cập nhật image tag mới và `imagePullPolicy: IfNotPresent`.

> **Lưu ý:** Nhánh `release/platform-integration` được bảo vệ bởi **Branch Protection**, nên CD cập nhật tag trên nhánh riêng **`gitops/manifests`** để không bị lỗi quyền push và không tạo vòng lặp CI.

---

## Bước 4: Cài ArgoCD tinh gọn trên K3s & áp dụng 2 Application

Trên VPS K3s (xem thêm [k3s-vps-setup.md](./k3s-vps-setup.md) để tạo Secret DB `logivern-secrets` trước):

```bash
# Cài ArgoCD vào namespace argocd
kubectl create namespace argocd
kubectl apply -n argocd -f https://raw.githubusercontent.com/argoproj/argo-cd/stable/manifests/install.yaml

# Chờ ArgoCD sẵn sàng
kubectl wait --for=condition=available deployment/argocd-server -n argocd --timeout=180s

# Lấy mật khẩu đăng nhập admin ban đầu
kubectl -n argocd get secret argocd-initial-admin-secret -o jsonpath="{.data.password}" | base64 -d; echo

# Đăng ký 2 Application (microservices + monitoring)
kubectl apply -f infra/argocd/application-logivern.yaml
kubectl apply -f infra/argocd/application-monitoring.yaml
```

Để mở giao diện ArgoCD an toàn qua SSH port-forward:
```bash
kubectl port-forward svc/argocd-server -n argocd 8443:443
# Truy cập https://localhost:8443 (user: admin)
```

---

## Bước 5: Truy cập Prometheus & Grafana trên K3s

Hai service đã được ArgoCD (`logivern-monitoring`) triển khai trong namespace `monitoring` với cấu hình giới hạn tài nguyên nhẹ cho VPS 4 GB RAM:

- **Prometheus**: `http://<VPS_IP>:30900` (hoặc `kubectl port-forward svc/prometheus -n monitoring 9090:9090`)
  - Vào **Status → Targets** để xác nhận job `logivern-pods` đang scrape `/actuator/prometheus` của các Pod.
- **Grafana**: `http://<VPS_IP>:30300` (hoặc `kubectl port-forward svc/grafana -n monitoring 3000:3000`)
  - Đăng nhập `admin` / đổi mật khẩu bằng Secret trước khi public production:
    ```bash
    kubectl create secret generic grafana-admin -n monitoring --from-literal=password='<MAT_KHAU_MANH>'
    ```
  - *(Nếu chưa tạo Secret, mật khẩu mặc định của Grafana là `admin` — nhớ đổi ngay trên môi trường thật).*
  - Mở **Dashboards → CCADRO → CCADRO Microservices Overview** để xem sẵn: Services UP, HTTP Request Rate, P95 Latency, JVM Heap Used, Process CPU Usage.
