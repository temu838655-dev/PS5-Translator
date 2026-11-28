# Release Notes — AI Translation & Narration Repair

## Release — 2026-11-27 (Signed with Build 1251+ Historical Keystore)

### Highlights
- **Khôi phục khóa ký lịch sử bản 1251+ (`keystore/dichgame.jks`)**: Chứng chỉ SHA-256 khớp 100% với bản phát hành chính thức (`33:EA:E1:AB:...:7F:CB`), cho phép người dùng đang cài bản cũ cập nhật thẳng trong app không cần gỡ cài đặt.
- **Giao diện Cài đặt & Cách dịch mới hoàn toàn**: Nền than ấm `#161514`, điểm nhấn vàng champagne `#F5C784`, biểu tượng vuông bo tròn sắc nét, banner `DỊCH GAME by Huyy Đâyy`, bố cục chuẩn cho toàn bộ màn hình `Cài đặt`, `Cách dịch`, `Giọng đọc`, `Phụ đề`, `Hồ sơ game`, và `Nhật ký lỗi` (không dùng Apple Intelligence).
- **Hỗ trợ đa API Key OpenAI & Gemini tự xoay vòng**: Quản lý danh sách nhiều khóa (Khóa 1, Khóa 2...) kèm chấm trạng thái xanh/vàng/đỏ, tự xoay khóa ngay trong cùng lượt dịch khi gặp 429/401/403, tự lùi sang OpenAI/CloudAPI hoặc dịch máy ngoại tuyến, và tuyệt đối không hiện thông báo lỗi lên màn hình game.
- **Tính năng mới thực thi đầy đủ**:
  - **Nhận tin mới**: Bật/tắt tự động kiểm tra và thông báo bản cập nhật mới.
  - **Bỏ câu cũ, đọc câu mới nhất**: Chỉ giữ 2 câu mới nhất khi thoại dồn lại.
  - **Giữ câu đủ lâu để đọc**: Giữ câu cuối 2–8 giây và giữ nhịp phụ đề mượt trên cả điện thoại và TV.
  - **Giữ câu hiện nhanh (Beta)**: Cho phép dịch câu thoại hiện ngắn (< 0,5 giây) nếu đọc giống nhau 2 lần.
  - **Thuyết minh / TTS mượt & giao diện trong game**: Giữ nguyên thứ tự hội thoại khi lùi sang Piper offline, thanh công cụ nổi 1 chạm, chỉnh độ mờ nền phụ đề (0–100%).

### Validation
- Unit tests (`:app:testDebugUnitTest`): toàn bộ bài kiểm thử đơn vị vượt qua 100%.
- Signed Release APKs (`:tv:assembleRelease` nhúng sẵn vào `app/src/main/assets/tv/DichGame-TV.apk` và `:app:assembleRelease`): xác thực chữ ký `apksigner` khớp hoàn toàn khóa lịch sử bản 1251+.

---

## Unreleased — 2026-11-26

Branch: `fix/ai-translation-tts-400-latency`

### Fixed in source
- Improved Gemini HTTP error reporting with provider message, status and selected detail fields.
- Prevented generic HTTP 400 responses from triggering the safety-settings retry path.
- Validated Gemini translation and TTS model identifiers before building endpoint URLs.
- Bounded Gemini translation output to 512 tokens.
- Selected low-latency defaults for new installations: `gemini-3.5-flash-lite` translation and `gemini-3.8-flash-lite-tts` narration. Existing saved model selections are not overwritten.
- Ensured non-empty translations are eligible for narration even when marked low-confidence.
- Buffered system-voice narration during asynchronous Android TextToSpeech initialization so early translated lines are not silently discarded.
- Restricted TTS endpoint fallback so invalid API-key responses do not cause an unnecessary second request.
- Reduced the waiting translation queue and prevented an old result from replacing current dialogue when newer work is pending.

### Tests added
- Gemini error-detail extraction and safety-settings fallback classification.
- TTS Interactions fallback classification.
- Gemini generateContent request JSON and output-token bound.
- Narration eligibility for uncertain and empty translations.

### Validation status
- GitHub Actions: pending for this branch.
- Real Gemini API: not verified; requires a valid API key with access to the selected models.
- Android device TTS/audio focus/background behavior: not verified.
- APK Release: not published. Do not treat this unreleased branch as a production build.


## Unreleased — enterprise reliability pass (2026-11-26)

- Android TV receiver: retry TCP listener and UDP discovery after transient socket failures.
- Android TV receiver: bound concurrent clients and pending socket queue to reduce thread/memory exhaustion risk.
- Android TV receiver: stop accepting work and close sockets/workers during service shutdown.
- CI: allow non-public branches to run tests/builds using an ephemeral runner-only signing key; label resulting artifacts CI-only and never publish them as a Release.
- No production APK Release was created. CI-only APKs, if produced, are not compatible with updating an existing installed app.
- GTA 6 gameplay, physical TV and console compatibility remain unverified.
