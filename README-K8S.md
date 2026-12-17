# Docker, CD và Kubernetes

## Các file
| File | Vai trò |
|---|---|
| `Dockerfile` | Build image BE |
| `Dockerfile.flyway` | Image chạy migration: Flyway CLI + các file SQL trong `db/migration` |
| `.github/workflows/cd.yml` | Khi có push vào `main`: build và đẩy 2 image lên `ghcr.io/<owner>/<repo>-be` và `...-migrate` (tag `latest` và theo commit) |
| `k8s/*.yaml` | Namespace, ConfigMap, Secret mẫu, Deployment, Service, Job migration |

`k8s/secret.yaml` được đưa vào `.gitignore`; không commit thông tin xác thực.

## Luồng triển khai
1. Sau khi workflow có trong `main`, push vào `main` kích hoạt CD build và đẩy image. Workflow này **không triển khai Kubernetes và không chạy Job migration**.
2. Chủ DB hoặc người được uỷ quyền xác nhận database đích, sao lưu, kiểm tra quyền và thử migration trên môi trường cô lập theo [quy trình database](agents-docs/be/03-database.md).
3. Người triển khai chạy **Job migration** bằng tài khoản `migrator` có đủ quyền.
4. Chỉ khi Job thành công, người triển khai cập nhật **Deployment** BE chạy bằng tài khoản ứng dụng không có quyền DDL.

Job là bước riêng phải được chạy và kiểm tra thủ công. BE vẫn bật Flyway khi khởi động để kiểm tra migration; nếu còn migration chờ, tài khoản ứng dụng không có quyền DDL có thể khiến BE khởi động thất bại.

## Chạy thử trên máy (Docker Desktop có Kubernetes)
Bật Kubernetes trong Docker Desktop, sau đó kiểm tra `kubectl config current-context` và `kubectl get nodes`. Chỉ tiếp tục khi đã xác nhận đúng cụm và database thử nghiệm cô lập; lệnh migration ghi vào database được cấu hình trong Secret.

Các lệnh dưới đây dùng namespace `quanlyvemaybay`. Điền cấu hình kết nối và thông tin xác thực riêng cho BE và migrator trong `k8s/secret.yaml`. Không in, commit hoặc chia sẻ file này.

```bash
# 1. Build image local (Docker Desktop dùng chung image với cụm K8s của nó)
docker build -t quanlyvemaybay-be:local .
docker build -f Dockerfile.flyway -t quanlyvemaybay-migrate:local .

# 2. Namespace, cấu hình, secret
kubectl apply -f k8s/namespace.yaml
kubectl apply -f k8s/configmap.yaml
cp k8s/secret.example.yaml k8s/secret.yaml      # rồi mở k8s/secret.yaml điền giá trị thật
kubectl apply -f k8s/secret.yaml

# 3. Chạy migration (chỉ khi không có Job flyway-migrate cũ)
sed 's#ghcr.io/dtu-team-6/quanlyphongvemaybay-be-migrate:latest#quanlyvemaybay-migrate:local#' k8s/migration-job.yaml | kubectl create -f -
kubectl -n quanlyvemaybay wait --for=condition=complete job/flyway-migrate --timeout=180s
kubectl -n quanlyvemaybay logs job/flyway-migrate

# 4. Chạy BE
sed 's#ghcr.io/dtu-team-6/quanlyphongvemaybay-be-be:latest#quanlyvemaybay-be:local#' k8s/deployment.yaml | kubectl apply -f -
kubectl apply -f k8s/service.yaml
kubectl -n quanlyvemaybay rollout status deployment/be
kubectl -n quanlyvemaybay logs deploy/be

# 5. Truy cập
kubectl -n quanlyvemaybay port-forward svc/be 8080:8080
```
`imagePullPolicy: IfNotPresent` có thể dùng lại image đã có. Sau khi build lại cùng tag `:local`, cần chủ động tạo lại pod BE để dùng image mới, sau khi đã xác nhận migration tương ứng thành công.

## Dùng image từ GHCR (sau khi CD chạy)
- Các manifest đang dùng `ghcr.io/dtu-team-6/quanlyphongvemaybay-be-be:latest` và `ghcr.io/dtu-team-6/quanlyphongvemaybay-be-migrate:latest`. Với repo khác, sửa đường dẫn image thành tên repo viết thường.
- Nên dùng tag theo cùng commit cho cả hai image thay vì `latest`; chính sách `IfNotPresent` có thể giữ image cũ khi dùng lại cùng tag.
- Package mới đẩy lên ghcr mặc định ở chế độ riêng tư. Hoặc đặt package thành công khai trong GitHub (Packages, Package settings), hoặc tạo `imagePullSecret` bằng token có quyền `read:packages` và thêm vào `spec.template.spec.imagePullSecrets`.

## Khi có migration mới
Sau khi CD build image mới, xác nhận đúng database, kiểm tra Job cũ và log của nó. Job trong manifest có `ttlSecondsAfterFinished: 3600`; nếu Job cũ vẫn tồn tại, chỉ xoá Job đã kết thúc sau khi xác nhận trạng thái, rồi tạo Job mới với image migration cùng phiên bản BE. Chờ Job thành công trước khi cập nhật Deployment.

Nếu Job lỗi hoặc Flyway báo lỗi validate/checksum, dừng triển khai và báo chủ DB; không tự chạy lại hoặc sửa lịch sử Flyway. Xem [quy trình database](agents-docs/be/03-database.md).

## Lưu ý
- Giới hạn quên mật khẩu theo IP hiện dùng địa chỉ kết nối trực tiếp (`getRemoteAddr()`), nên sau ingress/reverse proxy có thể thấy IP proxy thay vì IP người dùng. Nhiều người có thể bị áp chung giới hạn hoặc giới hạn không phản ánh đúng nguồn; cần kiểm tra trên hạ tầng thực tế trước khi triển khai.
- Chưa bật `server.forward-headers-strategy`. Nếu triển khai hỗ trợ IP qua proxy, người vận hành cần cấu hình chỉ tin proxy của mình, ngăn truy cập trực tiếp không qua proxy và bảo đảm proxy xóa hoặc ghi đè header IP do client gửi; kiểm thử chống giả mạo và giới hạn IP trước khi bật. Không chỉ bật nhận forwarded headers cho mọi nguồn.
- Dùng `kubectl create secret` hoặc file `secret.yaml` cục bộ; không commit mật khẩu. Kubernetes Secret không tự đảm bảo được mã hoá khi lưu; cần cấu hình bảo vệ Secret và quyền truy cập phù hợp cho cụm.
- `JWT_SECRET` và thông tin kết nối nhạy cảm được truyền qua Secret; không đưa vào ConfigMap hoặc image.
- Probe dùng kiểm tra cổng TCP vì dự án chưa có Spring Boot Actuator. Thêm Actuator sẽ cho phép dùng `/actuator/health`.
