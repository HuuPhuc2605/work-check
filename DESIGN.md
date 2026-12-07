# Work Check — Đặc tả thiết kế MVP

Trạng thái: Đã xác nhận để chuyển sang lập kế hoạch triển khai

## 1. Mục tiêu

Xây dựng hệ thống chấm công cho một cửa hàng, dưới 20 nhân viên. Nhân viên dùng ứng dụng Android để đăng nhập, tự động ghi nhận thời gian có mặt tại cửa hàng bằng vị trí. Admin xem công toàn cửa hàng và tính lương theo giờ trong một khoảng ngày được chọn.

Bản thử nghiệm chạy local bằng Docker. Kiến trúc phải giữ được khả năng deploy backend lên Google Cloud mà không phải thay đổi nghiệp vụ chính.

## 2. Phạm vi MVP

### Có trong MVP

- Ứng dụng Android native, phát hành bằng APK trực tiếp.
- Chỉ nhận địa chỉ email kết thúc bằng `@gmail.com`.
- Đăng ký bằng OTP gửi về Gmail, sau đó tạo mật khẩu.
- Đăng nhập bằng Gmail và mật khẩu.
- Đổi/quên mật khẩu bằng OTP.
- Một cửa hàng với bán kính mặc định 50 m.
- Tự bắt đầu ca khi vào vùng cửa hàng.
- Tự kết thúc ca khi ra vùng cửa hàng.
- Hoạt động khi nhân viên khóa màn hình hoặc đóng app, trong giới hạn của Android và quyền vị trí nền.
- Dung sai sự kiện vị trí tối đa 5 phút.
- Nhân viên xem công và tiền công của chính mình.
- Admin xem toàn bộ nhân viên, ca công và báo cáo.
- Nhân viên nhập lương giờ của mình; có lịch sử lương theo ngày hiệu lực.
- Tính lương theo khoảng ngày:

  ```text
  Tiền công = tổng số giờ hợp lệ × lương giờ áp dụng cho từng ngày
  ```

- Ghi nhận lỗi GPS, quyền vị trí, mạng, sự kiện trễ và ca bất thường.

### Chưa làm trong MVP

- Nhiều chi nhánh.
- Tính ca đêm, ca xoay, tăng ca hoặc ngày lễ.
- Tính bảo hiểm, thuế và bảng lương pháp lý.
- Lưu toàn bộ lịch sử đường đi GPS.
- Đồng bộ với máy chấm công vật lý.
- Phát hành qua Google Play.

## 3. Người dùng và quyền

### Nhân viên

- Đăng ký/đăng nhập bằng Gmail.
- Cấp quyền vị trí nền.
- Xem trạng thái chấm công hiện tại.
- Xem lịch sử công của bản thân.
- Chọn khoảng ngày để xem tổng giờ và tiền công.
- Nhập hoặc cập nhật lương giờ của bản thân.

### Admin

- Được xác định bằng danh sách Gmail cấu hình trước.
- Quản lý nhân viên.
- Cấu hình tọa độ cửa hàng và bán kính 50 m.
- Xem công của toàn bộ cửa hàng.
- Chọn khoảng ngày để tính tổng giờ và tổng tiền.
- Xem, xác nhận hoặc xử lý ca lỗi.
- Xem lịch sử đổi lương và các thao tác quản trị.

## 4. Kiến trúc đề xuất

### Client

Ứng dụng Android native viết bằng Kotlin. App sử dụng geofencing/background location để nhận sự kiện vào/ra khi app ở nền. Ứng dụng hiển thị cùng một sản phẩm nhưng thay đổi màn hình theo role `EMPLOYEE` hoặc `ADMIN`.

### Backend

Backend là API chạy trong Docker, gồm các module:

- Authentication và OTP.
- User/role management.
- Store/geofence configuration.
- Attendance event processing.
- Payroll calculation.
- Reporting.
- Audit log.

### Dữ liệu

PostgreSQL là cơ sở dữ liệu chính. Local dùng Docker Compose. Khi deploy Google Cloud, giữ nguyên container backend và dùng cơ sở dữ liệu có lưu trữ bền vững. Thông tin môi trường, khóa ký, secret email và database credential không đưa vào APK hoặc git.

### Email

OTP được gửi qua dịch vụ email transactional. Hệ thống không nhận hoặc lưu mật khẩu Gmail của người dùng. Google OAuth không thuộc phạm vi MVP.

## 5. Luồng chấm công

### Sự kiện vào

1. Android nhận `ENTER` từ geofence.
2. App kiểm tra quyền vị trí, độ chính xác GPS và trạng thái mạng.
3. App gửi sự kiện có mã duy nhất lên backend.
4. Backend kiểm tra khoảng cách tới tọa độ cửa hàng.
5. Nếu chưa có ca mở, tạo ca mới.
6. Nếu sự kiện trễ không quá 5 phút, chấp nhận và lưu cả thời điểm thiết bị phát hiện lẫn thời điểm server nhận.

### Sự kiện ra

1. Android nhận `EXIT`.
2. App gửi sự kiện lên backend.
3. Backend tìm ca đang mở của nhân viên.
4. Đóng ca và tính thời lượng.
5. Nếu trễ quá 5 phút, đánh dấu `NEEDS_REVIEW` để admin xử lý.

### Quy tắc an toàn

- Sự kiện trùng mã không được tạo ca trùng.
- `EXIT` không có ca mở tạo lỗi, không tự tạo ca mới.
- Mất mạng không được coi là chấm công hợp lệ; app ghi trạng thái lỗi để hiển thị cho người dùng và admin.
- Từ chối quyền vị trí không được coi là chấm công hợp lệ.
- Ca lỗi không tự cộng vào tiền công cho đến khi admin xác nhận.
- Không lưu lịch sử GPS liên tục; chỉ lưu các sự kiện vào/ra và metadata cần kiểm tra.

## 6. Tính lương

Màn hình tính lương có bộ chọn:

```text
Từ ngày [dd/mm/yyyy]  Đến ngày [dd/mm/yyyy]
```

Ngày đầu và ngày cuối đều được tính. Báo cáo gồm:

- Tổng số giờ hợp lệ.
- Tổng tiền công.
- Chi tiết từng ngày.
- Số ca lỗi/cần kiểm tra.
- Lương giờ áp dụng.

Lương giờ phải có lịch sử ngày hiệu lực. Khi lương thay đổi, mức mới áp dụng từ ngày được chọn; các ca trước ngày đó giữ mức cũ. Cách này tránh việc chỉnh lương hiện tại làm thay đổi báo cáo lịch sử.

## 7. Màn hình chính

### Nhân viên

- Đăng ký/đăng nhập.
- Xin quyền vị trí và hướng dẫn bật quyền nền.
- Trang chính: trạng thái ca, khoảng cách tới cửa hàng, thời gian đang làm, GPS/mạng/quyền.
- Công của tôi: bộ chọn khoảng ngày, tổng giờ, lương giờ, tiền công và danh sách ca.
- Hồ sơ: Gmail, đổi mật khẩu, lương giờ và lịch sử lương.

### Admin

- Tổng quan theo khoảng ngày.
- Danh sách nhân viên.
- Chi tiết công từng nhân viên.
- Ca lỗi/cần kiểm tra.
- Cài đặt cửa hàng.
- Lịch sử lương và audit log.

Giao diện ưu tiên nền sáng, chữ dễ đọc, một thao tác chính trên mỗi màn hình. Màu trạng thái: xanh hợp lệ, vàng cần kiểm tra, đỏ lỗi.

## 8. Mô hình dữ liệu tối thiểu

- `users`: Gmail, role, trạng thái, thông tin thiết bị.
- `otp_requests`: mã OTP đã hash, thời hạn, số lần thử, trạng thái.
- `stores`: tên, latitude, longitude, radius.
- `hourly_rate_history`: user_id, mức lương giờ, effective_from, effective_to.
- `attendance_sessions`: user_id, started_at, ended_at, duration, status.
- `attendance_events`: loại sự kiện, tọa độ, accuracy, device_time, received_at, network status.
- `audit_logs`: người thao tác, hành động, đối tượng, thời gian, metadata.

## 9. Bảo mật và riêng tư

- Chỉ chấp nhận email `@gmail.com`.
- OTP dùng một lần, hết hạn sau thời gian ngắn và có rate limit.
- Mật khẩu lưu bằng Argon2 hoặc bcrypt.
- API bắt buộc HTTPS khi deploy.
- Admin allowlist được lưu ở backend, không tin role do app tự gửi.
- Kiểm tra quyền sở hữu phiên đăng nhập ở mọi API.
- APK được ký bằng khóa phát hành cố định.
- Ghi nhận mock location nếu Android cung cấp cờ này, nhưng coi đây là tín hiệu cảnh báo chứ không phải biện pháp chống giả mạo tuyệt đối.
- Cho người dùng biết khi vị trí nền đang được sử dụng.

## 10. Kiểm thử nghiệm thu

- Đăng ký, OTP, đăng nhập, đổi và quên mật khẩu.
- Từ chối, cấp lại và thu hồi quyền vị trí.
- Vào/ra bán kính 50 m.
- Khóa màn hình, đóng app, khởi động lại điện thoại.
- Mất mạng, GPS yếu, pin yếu và app bị Android hạn chế nền.
- Sự kiện trễ dưới và trên 5 phút.
- Sự kiện trùng, vào/ra sai thứ tự và nhiều nhân viên cùng chấm.
- Đổi lương giữa kỳ.
- Tính lương với khoảng ngày, ngày biên và ca lỗi.
- Kiểm tra role nhân viên/admin và truy cập chéo dữ liệu.
- Đo thời gian tải màn hình chính và báo cáo, mục tiêu dưới 2 giây trong quy mô MVP.

## 11. Lộ trình triển khai

### Giai đoạn 1 — Local MVP

- Docker Compose.
- PostgreSQL local.
- API authentication, user, store, attendance, payroll.
- APK debug/release nội bộ.
- Kiểm thử bằng một cửa hàng thật.

### Giai đoạn 2 — Pilot

- Ký APK release.
- Cấu hình OTP email thật.
- Kiểm tra nhiều mẫu điện thoại Android.
- Theo dõi tỷ lệ sự kiện trễ, lỗi GPS và lỗi nền.
- Chốt quy trình admin xử lý ca lỗi.

### Giai đoạn 3 — Google Cloud

- Deploy container backend.
- Dùng database có persistent storage.
- Cấu hình HTTPS, domain, secret và backup.
- Đổi endpoint trong app từ local sang production.
- Thiết lập logging, monitoring và quy trình cập nhật APK.

## 12. Decision Log

| Quyết định | Phương án khác | Lý do |
|---|---|---|
| Android native Kotlin | PWA, Flutter/React Native | Cần background location khi khóa/đóng app |
| Phát hành APK trực tiếp | Google Play | Phù hợp giai đoạn thử nghiệm nội bộ |
| Gmail OTP + mật khẩu riêng | Google OAuth | Đúng yêu cầu đăng ký Gmail rồi tạo mật khẩu |
| Chỉ nhận `@gmail.com` | Mọi email | Phạm vi người dùng đã xác định |
| Bán kính 50 m | 100 m hoặc cấu hình tự do | Cân bằng độ chính xác cho một cửa hàng |
| Dung sai sự kiện 5 phút | Không dung sai | Bù cho độ trễ background geofence |
| Lương theo giờ có lịch sử hiệu lực | Chỉ lưu mức hiện tại | Giữ đúng báo cáo lịch sử |
| Không lưu GPS liên tục | Lưu toàn bộ đường đi | Giảm rủi ro riêng tư và dung lượng |

## 13. Rủi ro cần theo dõi

- Android có thể trì hoãn hoặc hạn chế sự kiện vị trí nền để tiết kiệm pin.
- Người dùng có thể giả lập vị trí; cần audit và xử lý ca bất thường.
- APK ngoài CH Play cần quy trình cập nhật và hướng dẫn cài đặt rõ ràng.
- GPS trong nhà hoặc khu vực nhiều nhà cao tầng có thể sai; bán kính 50 m cần được kiểm thử thực tế.
- Khi mất mạng, hệ thống không xác nhận chấm công tự động; admin cần quy trình xử lý thủ công.
