# Work Check — Kế hoạch triển khai MVP

Tham chiếu: [DESIGN.md](./DESIGN.md)

## 1. Mục tiêu triển khai

Tạo một MVP chạy được trên điện thoại Android và backend local bằng Docker, sau đó có thể đưa backend lên Google Cloud bằng cách thay đổi cấu hình môi trường. MVP phải hỗ trợ đăng ký Gmail bằng OTP, chấm công tự động nền theo geofence, báo cáo công và tính lương theo giờ trong khoảng ngày.

## 2. Kiến trúc kỹ thuật được chọn

### Android

- Kotlin native.
- Jetpack Compose cho giao diện mobile.
- Android Geofencing API để nhận sự kiện vào/ra.
- Fused Location Provider để kiểm tra vị trí và độ chính xác.
- Secure storage cho token phiên đăng nhập.
- APK release được ký bằng khóa phát hành riêng.

### Backend

- FastAPI/Python REST API.
- PostgreSQL.
- SQLAlchemy và Alembic cho mô hình dữ liệu/migration.
- Docker Compose cho local.
- JWT access token ngắn hạn và refresh token có thể thu hồi.
- Dịch vụ email transactional cho OTP.

### Google Cloud

- Backend container deploy lên Cloud Run hoặc dịch vụ container tương đương.
- PostgreSQL production dùng dịch vụ có persistent storage.
- HTTPS, domain, secret management, logging và backup phải được cấu hình trước pilot thật.

## 3. Thứ tự triển khai

```text
Nền tảng local
  → Auth và phân quyền
  → Dữ liệu cửa hàng/người dùng
  → App Android cơ bản
  → Geofence và chấm công
  → Tính lương/báo cáo
  → Hardening và kiểm thử thiết bị
  → Google Cloud
  → APK pilot
```

## 4. Giai đoạn 0 — Chuẩn bị dự án

### Công việc

- Tạo repository và quy ước branch.
- Tạo cấu trúc thư mục backend, Android và hạ tầng.
- Tạo Docker Compose gồm API và PostgreSQL.
- Tạo file `.env.example`; không commit secret thật.
- Thiết lập formatter, linter, test runner và migration.
- Ghi lại Android minimum SDK/target SDK sau khi kiểm tra nhóm điện thoại pilot.

### Kết quả nghiệm thu

- Một lệnh khởi động được PostgreSQL và API local.
- Health check API trả về trạng thái sẵn sàng.
- Migration rỗng chạy được từ đầu.
- Android app mở được màn hình khởi động và gọi được health endpoint local.

## 5. Giai đoạn 1 — Tài khoản và phân quyền

### Backend

- Tạo bảng user, role, OTP request, refresh session và audit log.
- Kiểm tra chỉ nhận email `@gmail.com`.
- Tạo OTP ngẫu nhiên, hash trước khi lưu, có thời hạn và giới hạn thử.
- Endpoint gửi OTP, xác nhận OTP, tạo mật khẩu, đăng nhập, refresh token, đổi mật khẩu.
- Hash mật khẩu bằng Argon2 hoặc bcrypt.
- Kiểm tra admin allowlist ở backend.

### Android

- Màn hình nhập Gmail.
- Màn hình nhập OTP.
- Màn hình tạo/đổi mật khẩu.
- Lưu token phiên trong vùng lưu trữ an toàn.
- Đăng xuất và xử lý token hết hạn.

### Nghiệm thu

- Gmail không hợp lệ bị từ chối.
- OTP sai/hết hạn/bị thử quá số lần bị xử lý đúng.
- Nhân viên không đọc được dữ liệu admin.
- Admin không thể giả mạo role bằng dữ liệu từ app.

## 6. Giai đoạn 2 — Cửa hàng và hồ sơ nhân viên

### Backend

- Tạo store với latitude, longitude và radius mặc định 50 m.
- API admin cấu hình vị trí cửa hàng.
- API hồ sơ nhân viên.
- Bảng lịch sử lương giờ với ngày hiệu lực.
- Phân quyền admin/employee cho từng endpoint.

### Android

- Hồ sơ nhân viên.
- Nhập lương giờ.
- Xem lịch sử lương.
- Admin xem và chỉnh cấu hình cửa hàng.

### Nghiệm thu

- Chỉ admin được đổi tọa độ và bán kính.
- Nhân viên chỉ đổi được dữ liệu cá nhân được cho phép.
- Đổi lương tạo bản ghi lịch sử, không ghi đè lịch sử cũ.

## 7. Giai đoạn 3 — Geofence và chấm công

### Android

- Xin foreground location trước.
- Hướng dẫn xin background location ở bước tiếp theo.
- Đăng ký geofence bán kính 50 m.
- Xử lý `ENTER`, `EXIT`, permission denied, provider disabled và app restart.
- Gửi event có id duy nhất, thời gian thiết bị, tọa độ, accuracy, network status và mock-location signal nếu có.
- Khôi phục geofence sau reboot hoặc app update khi hệ điều hành cho phép.

### Backend

- Xác thực event bằng user/session.
- Tính lại khoảng cách tới cửa hàng ở server.
- Chống event trùng.
- Tạo/đóng attendance session.
- Phân loại event trễ tối đa 5 phút và event cần kiểm tra.
- Không công nhận event nếu app báo mất mạng hoặc vị trí không hợp lệ.

### Nghiệm thu

- Vào vùng 50 m tạo một ca duy nhất.
- Ra vùng 50 m đóng đúng ca đang mở.
- Khóa màn hình và đóng app vẫn nhận được event trong điều kiện Android cho phép.
- Event trễ ≤5 phút được chấp nhận.
- Event trễ >5 phút thành `NEEDS_REVIEW`.
- Event trùng, sai thứ tự và không có ca mở không làm hỏng dữ liệu.

## 8. Giai đoạn 4 — Công, lương và báo cáo

### Backend

- API danh sách ca theo khoảng ngày.
- API tổng giờ hợp lệ.
- API tính tiền theo lương có hiệu lực ở từng ngày.
- API admin tổng hợp toàn cửa hàng.
- API xử lý ca lỗi với audit log.

### Android

- Trang trạng thái ca hiện tại.
- Trang “Công của tôi”.
- Bộ chọn từ ngày/đến ngày.
- Chi tiết từng ngày.
- Tổng giờ, lương giờ và tổng tiền.
- Màn hình admin tổng hợp và ca cần xử lý.

### Nghiệm thu

- Khoảng ngày bao gồm cả ngày bắt đầu và ngày kết thúc.
- Ca lỗi chưa duyệt không được cộng tự động.
- Đổi lương giữa kỳ dùng đúng mức theo ngày hiệu lực.
- Nhân viên không xem được tổng hợp của người khác.
- Admin xem được toàn bộ cửa hàng.

## 9. Giai đoạn 5 — Kiểm thử và hardening

### Kiểm thử chức năng

- Auth, OTP, role, store, geofence, ca công, lương và báo cáo.
- Mất mạng, GPS yếu, quyền bị thu hồi, pin yếu.
- Khóa màn hình, đóng app, reboot và cập nhật APK.
- Nhiều nhân viên cùng vào/ra.

### Kiểm thử thiết bị

- Ít nhất ba mẫu Android phổ biến trong nhóm nhân viên.
- Kiểm tra Android battery optimization.
- Kiểm tra vị trí trong nhà, ngoài trời và khu vực GPS kém.
- Kiểm tra hành vi khi người dùng bật mock location.

### Hardening

- HTTPS bắt buộc ngoài local.
- Rate limit OTP và đăng nhập.
- Kiểm tra input và quyền ở mọi API.
- Backup database.
- Log lỗi không chứa mật khẩu, OTP nguyên văn hoặc token.
- APK release được ký và kiểm tra checksum trước khi phát hành.

## 10. Giai đoạn 6 — Deploy Google Cloud

### Công việc

- Tạo project, billing alert và service account tối thiểu quyền.
- Tạo production database có persistent storage.
- Build và push backend image.
- Deploy API container.
- Gắn domain và HTTPS.
- Cấu hình secret email, JWT, database và admin allowlist.
- Cấu hình log, health check, alert và backup.
- Chuyển app Android từ API local sang API production bằng build config release.

### Nghiệm thu

- API production có HTTPS và health check.
- Database không mất dữ liệu khi container restart.
- OTP gửi được tới Gmail thật.
- App release đăng nhập, nhận geofence event và xem báo cáo production.
- Có quy trình rollback backend và APK.

## 11. Deliverables

- `DESIGN.md`: đặc tả đã xác nhận.
- `IMPLEMENTATION_PLAN.md`: kế hoạch triển khai này.
- Docker Compose local.
- Backend API và database migrations.
- Android APK debug để kiểm thử.
- Android APK release đã ký cho pilot.
- Tài liệu cài APK và cấp quyền vị trí.
- Tài liệu deploy Google Cloud.
- Checklist nghiệm thu và xử lý ca lỗi.

## 12. Tiêu chí hoàn thành MVP

MVP được coi là hoàn thành khi một nhóm nhân viên thật có thể:

1. Đăng ký bằng Gmail OTP.
2. Tạo mật khẩu và đăng nhập.
3. Cấp quyền vị trí nền.
4. Đến cửa hàng để tự mở ca.
5. Rời cửa hàng để tự đóng ca.
6. Xem công và tiền của mình theo khoảng ngày.
7. Admin xem, xử lý ca lỗi và xem tổng hợp toàn cửa hàng.
8. Chạy được local bằng Docker và production trên Google Cloud.

## 13. Các quyết định cần giữ nguyên trong triển khai

- Không lưu mật khẩu Gmail.
- Không lưu GPS liên tục.
- Không tính ca lỗi vào lương nếu chưa được admin duyệt.
- Không để client tự quyết định role hoặc số tiền lương cuối cùng.
- Mọi sự kiện chấm công phải có audit trail.
- Background location phải được giải thích rõ cho người dùng và có màn hình hướng dẫn quyền.
