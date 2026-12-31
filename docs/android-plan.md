# Kế hoạch app Android SACA

Mục tiêu: gỡ và khôi phục app ngay trên điện thoại (Android 11+), không cần máy tính, Shizuku hay quyền trợ năng.

## Luồng chính
1. Bấm **Kết nối**, đồng ý ghi màn hình. App mở Cài đặt nhà phát triển.
2. Người dùng bật Gỡ lỗi không dây, bấm ghép nối bằng mã.
3. App đọc mã 6 số bằng OCR trên máy, tìm port qua mDNS, ghép nối, rồi kết nối.
4. Dừng ghi màn hình ngay khi có kết quả. Nếu OCR không được, nhập mã trên thông báo.
5. Hiện danh sách app: tìm, chọn nhiều, gỡ, khôi phục.

## Phân việc
Giao diện chung: `core/Contracts.kt`. Mỗi phần chỉ sửa thư mục của mình.

| Phần | Thư mục | Nội dung |
|---|---|---|
| ADB | `adb/` | Khóa, mDNS, ghép nối, kết nối, chạy lệnh shell |
| Ghép nối | `pairing/` | Ghi màn hình, OCR, thông báo nhập mã, service |
| Gói | `packages/`, CI, README | Liệt kê, gỡ, khôi phục, cảnh báo app quan trọng, unit test |
| Giao diện | `ui/`, `res/` | Màn hình kết nối, danh sách app, tiến trình, tiếng Việt và Anh |
| Tổ trưởng | Khung Gradle, manifest, `core/` | Ghép, build, rà soát |

## Nguyên tắc an toàn
- Ảnh chụp chỉ nằm trong RAM, không lưu, không gửi, không ghi mã vào log.
- App quan trọng phải có cảnh báo riêng trước khi gỡ.
- Tên gói được kiểm tra định dạng trước khi đưa vào lệnh shell.

## Cần thử trên máy thật
Ghép nối, OCR trên giao diện Cài đặt của từng hãng, kết nối lại sau khi khởi động lại máy.
