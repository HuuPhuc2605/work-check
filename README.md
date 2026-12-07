# Work Check

MVP chấm công Android theo vị trí cửa hàng.

## Khởi động local

1. Sao chép `.env.example` thành `.env` nếu cần thay đổi cấu hình.
2. Chạy:

   ```powershell
   docker compose up --build
   ```

3. Kiểm tra:

   - API: http://localhost:8000/health
   - Database health: http://localhost:8000/health/db
   - Swagger: http://localhost:8000/docs

## Thử auth local

Khi chạy Docker local, `EXPOSE_DEV_OTP=true` nên API trả `dev_otp` trong response của `POST /auth/request-otp`. Tùy chọn này chỉ dành cho local; production phải đặt `EXPOSE_DEV_OTP=false` và nối dịch vụ gửi email thật.

Các endpoint hiện có:

- `POST /auth/request-otp`
- `POST /auth/register`
- `POST /auth/login`
- `POST /auth/reset-password`
 - `GET /auth/me`
 - `GET /store` (admin/employee)
 - `PUT /store` (admin only)
 - `GET /profile/me`
 - `GET /profile/me/hourly-rates`
 - `POST /profile/me/hourly-rates`
 - `GET /admin/users` (admin only)
 - `GET/POST /admin/users/{user_id}/hourly-rates` (admin only)
- `POST /attendance/events` (ENTER/EXIT, server geofence validation)
- `POST /attendance/errors`
- `GET /attendance/me/current`
- `GET /admin/attendance/errors` (admin only)

## Chạy test backend không cần Docker

```powershell
python -m pip install -e ".\backend[dev]"
python -m pytest .\backend\tests
```

## Build Android debug APK

SDK Android 36 và Gradle wrapper nằm trong thư mục `android/`:

```powershell
cd android
./gradlew.bat assembleDebug
```

APK được tạo tại `android/app/build/outputs/apk/debug/app-debug.apk`.

The Android UI now supports a password show/hide eye, a device-local background image selected from the gallery, and a pinned home-screen shortcut using that image. Android may keep the original launcher icon and ask the user to confirm the new shortcut.

Bản Android hiện đã có màn hình đăng nhập/đăng ký, OTP local, hồ sơ, nhập lương giờ và admin cấu hình cửa hàng. Token hiện chỉ giữ trong bộ nhớ phiên; lưu trữ an toàn sẽ được hoàn thiện ở bước hardening.

Phase 3 đã thêm Android Geofencing API, foreground/background location permission, khôi phục geofence sau reboot/app update và WorkManager gửi lại lỗi khi mạng trở lại. Android/OEM vẫn có thể giới hạn vị trí nền nếu người dùng tắt quyền hoặc tắt tối ưu pin; cần kiểm thử trên thiết bị thật trước pilot.

## Cấu trúc hiện tại

```text
backend/       FastAPI API, database session và Alembic
DESIGN.md      Đặc tả thiết kế đã xác nhận
IMPLEMENTATION_PLAN.md  Kế hoạch triển khai
docker-compose.yml      PostgreSQL + API local
```

Khi test trên điện thoại thật cùng Wi-Fi với máy chạy Docker, dùng IP LAN của máy:

```powershell
cd android
./gradlew.bat assembleDebug -PapiBaseUrl=http://192.168.1.11:8000
```

## Google Cloud deployment

Backend production deployment is prepared for Cloud Run + Cloud SQL PostgreSQL + Artifact Registry + Secret Manager. The deployment script also creates/updates a Cloud Run migration job and sends production OTP through Gmail SMTP using an App Password.

See [`deploy/gcp/README.md`](deploy/gcp/README.md) and run [`deploy/gcp/deploy.ps1`](deploy/gcp/deploy.ps1) after providing your Google Cloud project, Cloud SQL connection name, admin Gmail and Secret Manager secrets.
