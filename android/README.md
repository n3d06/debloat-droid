# Debloat Droid

App chạy ngay trên điện thoại để gỡ, tắt và khôi phục ứng dụng, kể cả ứng dụng hệ thống. App kết nối với chính máy đó qua **Gỡ lỗi không dây**, nên không cần máy tính, root, Shizuku hay quyền trợ năng.

> **Đây là bản thử nghiệm, mới chạy trên rất ít máy.** Hãy sao lưu dữ liệu trước khi dùng.

## Yêu cầu

- Android 11 trở lên.
- Máy đang kết nối Wi-Fi.
- Đã bật Tùy chọn nhà phát triển (thường là vào Giới thiệu điện thoại, bấm 7 lần vào Số bản dựng).

## Cài đặt và ghép nối

1. Mở mục **Releases** của repo trên GitHub, tải file `debloat-droid-….apk` mới nhất rồi cài.
2. Mở Debloat Droid, bấm **Kết nối** và đồng ý ghi màn hình. Nếu máy hỏi, hãy chọn ghi **toàn bộ màn hình**.
3. Trong Tùy chọn nhà phát triển, bật **Gỡ lỗi không dây**, rồi chọn **Ghép nối thiết bị bằng mã ghép nối**.
4. Giữ hộp thoại có mã 6 số trên màn hình. App tự đọc mã, ghép nối và kết nối.
5. Nếu app không đọc được mã, hãy nhập mã vào thông báo của Debloat Droid. Đừng đóng hộp thoại mã trong lúc nhập.

Các bản trong **Releases** dùng chung một chữ ký nên cài đè để cập nhật được. APK từ tab **Actions** hoặc tự build có chữ ký khác: muốn chuyển qua lại, hãy gỡ Debloat Droid rồi cài lại và ghép nối lại.

## Quyền và lý do

| Quyền | Lý do |
|---|---|
| Ghi màn hình (hỏi mỗi lần) | Đọc mã ghép nối. Ảnh được xử lý trên máy, chỉ nằm trong RAM, không lưu và không gửi đi. Việc ghi dừng khi ghép nối có kết quả. |
| Thông báo | Hiện trạng thái ghép nối và ô nhập mã |
| Mạng | Tìm và kết nối tới dịch vụ gỡ lỗi trên chính máy này |
| Dịch vụ chạy nền | Giữ việc ghép nối hoạt động khi bạn đang ở trong Cài đặt |
| Truy cập dữ liệu sử dụng (chỉ khi bạn đồng ý) | Hiện dung lượng và sắp xếp theo lần dùng cuối. Dữ liệu chỉ nằm trên máy. |
| Xem danh sách ứng dụng (một số máy như Xiaomi hỏi riêng) | Hiện tên và icon các ứng dụng đã cài |

## Tính năng

- **Tắt** app để giữ dữ liệu và bật lại được, hoặc **Gỡ** hẳn.
- **App rác**: gợi ý app quảng cáo, theo dõi kèm giải thích và mức độ an toàn. Danh sách do dự án tự chọn, đã đối chiếu với [UAD-ng](https://github.com/Universal-Debloater-Alliance/universal-android-debloater-next-generation) và [android-debloat-list](https://github.com/MuntashirAkon/android-debloat-list).
- **Lịch sử**: xem từng lượt đã làm và hoàn tác cả lượt.
- **Sao lưu**: lưu danh sách app đã gỡ hoặc tắt ra file, rồi áp dụng lại sau khi khôi phục cài đặt gốc hoặc trên máy khác.
- **Sắp xếp** theo tên, dung lượng hoặc lần dùng cuối.
- **8 ngôn ngữ**: Việt, Anh, Tây Ban Nha, Bồ Đào Nha (Brazil), Indonesia, Hindi, Nga và Trung giản thể. App theo ngôn ngữ của máy; từ Android 13 có thể chọn riêng cho Debloat Droid trong Cài đặt.

## Rủi ro và cách khôi phục

Gỡ nhầm ứng dụng hệ thống có thể làm máy mất chức năng hoặc không khởi động được. App đánh dấu những gói quan trọng đã biết, nhưng danh sách này **không đầy đủ**. Đừng gỡ gói mà bạn không biết rõ.

- **Ứng dụng hệ thống** chỉ bị gỡ cho người dùng chính, file cài vẫn còn trong máy. Bạn có thể khôi phục ngay trong Debloat Droid, nhưng dữ liệu của ứng dụng đó có thể đã mất.
- **Ứng dụng hệ thống không cho gỡ** sẽ được tắt thay thế. Bạn có thể bật lại trong Debloat Droid.
- **Ứng dụng tự cài** bị gỡ hẳn cùng dữ liệu. Debloat Droid không khôi phục được, bạn phải cài lại từ cửa hàng hoặc file APK.

Nếu không mở được Debloat Droid nhưng máy đã bật gỡ lỗi và máy tính đã được cấp quyền, hãy khôi phục từ máy tính:

```bash
adb shell cmd package install-existing --user 0 <tên.gói>
adb shell pm enable --user 0 <tên.gói>
```

Nếu máy không khởi động được và ADB cũng không vào được, có thể bạn phải khôi phục cài đặt gốc, việc này xóa hết dữ liệu.

Khi dùng xong, nên tắt Gỡ lỗi không dây.

## Giới hạn

- Chỉ hỗ trợ người dùng chính (user 0), không hỗ trợ hồ sơ công việc hay người dùng phụ.
- Giao diện Cài đặt mỗi hãng một khác, nên việc tự đọc mã có thể không hoạt động trên một số máy.
- Gỡ lỗi không dây có thể tự tắt khi khởi động lại máy hoặc đổi Wi-Fi. Khi đó cần bật lại trước khi kết nối.
- Một số hãng chặn việc gỡ hoặc tắt ứng dụng hệ thống. Khi đó Debloat Droid báo lỗi của máy.
- Bản cập nhật hệ thống có thể cài lại ứng dụng đã gỡ.

## Tự build

Cần JDK 21 và Android SDK (API 36). Chạy trong thư mục `android/`:

```bash
./gradlew testDebugUnitTest assembleRelease
```

APK nằm ở `app/build/outputs/apk/release/app-release.apk`.

Mặc định APK được ký bằng khóa debug. Để ký bản phát hành, đặt biến môi trường `RELEASE_KEYSTORE` (đường dẫn file khóa) và `RELEASE_KEYSTORE_PASSWORD` trước khi build. Không đưa file khóa hay mật khẩu vào repo.

## Phát hành

1. Tăng `versionCode` và `versionName` trong `app/build.gradle.kts`, sửa `release-notes.md` rồi commit vào `main`.
2. Tạo tag trùng với `versionName`, ví dụ `git tag v1.0.1`.
3. Đẩy code và tag **cùng lúc**: `git push --atomic origin main v1.0.1`. Chỉ workflow Release build, còn Build tự bỏ qua. Release chạy test, ký APK và đăng lên **Releases**.

Khóa ký nằm trong hai secret `RELEASE_KEYSTORE_BASE64` và `RELEASE_KEYSTORE_PASSWORD` của repo, alias là `debloat-droid`. GitHub không cho tải secret về, nên hãy giữ một bản sao lưu file khóa và mật khẩu ở nơi khác: mất khóa thì không phát hành được bản cập nhật cài đè.
