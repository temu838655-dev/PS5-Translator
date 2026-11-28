import SwiftUI
import AVFoundation

private enum SettingsPalette {
    static let background = Color(red: 0.055, green: 0.055, blue: 0.065)
    static let card = Color(red: 0.14, green: 0.14, blue: 0.16)
    static let gold = Color(red: 0.98, green: 0.76, blue: 0.49)
    static let muted = Color(red: 0.62, green: 0.62, blue: 0.67)
    static let divider = Color.white.opacity(0.10)
}

struct AppSettingsView: View {
    @Environment(\.dismiss) private var dismiss
    @Binding var keys: String
    @Binding var game: String
    @Binding var originalLanguage: String
    @Binding var tvSize: Double
    @Binding var tvSpeak: Bool
    let onSaveKeys: () -> Void

    var body: some View {
        NavigationStack {
            ZStack {
                SettingsPalette.background.ignoresSafeArea()
                ScrollView {
                    VStack(alignment: .leading, spacing: 24) {
                        VStack(alignment: .leading, spacing: 5) {
                            Text("Cài đặt")
                                .font(.system(size: 34, weight: .bold))
                                .foregroundStyle(.white)
                            Text("Tùy chỉnh trải nghiệm dịch game")
                                .font(.system(size: 13))
                                .foregroundStyle(SettingsPalette.muted)
                        }
                        .padding(.top, 14)

                        HStack(spacing: 14) {
                            Image(systemName: "gamecontroller.fill")
                                .font(.system(size: 30))
                                .foregroundStyle(SettingsPalette.gold)
                                .frame(width: 64, height: 64)
                                .background(SettingsPalette.gold.opacity(0.12), in: RoundedRectangle(cornerRadius: 18))
                            VStack(alignment: .leading, spacing: 4) {
                                Text("DICH GAME")
                                    .font(.system(size: 22, weight: .black, design: .rounded))
                                    .foregroundStyle(SettingsPalette.gold)
                                Text("by Huy Đâyy")
                                    .font(.system(size: 15, weight: .medium, design: .serif).italic())
                                    .foregroundStyle(.white)
                                Text("Dịch game mọi lúc mọi nơi")
                                    .font(.system(size: 12))
                                    .foregroundStyle(SettingsPalette.muted)
                            }
                            Spacer(minLength: 0)
                            Image(systemName: "chevron.right")
                                .foregroundStyle(SettingsPalette.gold)
                        }
                        .padding(16)
                        .background(SettingsPalette.card, in: RoundedRectangle(cornerRadius: 22))
                        .overlay(RoundedRectangle(cornerRadius: 22).stroke(SettingsPalette.gold.opacity(0.55), lineWidth: 1))

                        settingsGroup {
                            NavigationLink {
                                TranslationSettingsView(keys: $keys, onSave: onSaveKeys)
                            } label: {
                                SettingsRow(icon: "character.bubble", color: .orange, title: "Cách dịch", value: keys.isEmpty ? "Chưa thêm khóa" : "Google Gemini")
                            }
                            settingsDivider
                            NavigationLink {
                                VoiceSettingsView()
                            } label: {
                                SettingsRow(icon: "waveform", color: .pink, title: "Giọng đọc", value: "Giọng hệ thống iOS")
                            }
                            settingsDivider
                            NavigationLink {
                                SubtitleSettingsView(tvSize: $tvSize, tvSpeak: $tvSpeak)
                            } label: {
                                SettingsRow(icon: "captions.bubble", color: .blue, title: "Phụ đề", value: "Thiết lập trên TV")
                            }
                            settingsDivider
                            NavigationLink {
                                GameProfileSettingsView(game: $game, originalLanguage: $originalLanguage)
                            } label: {
                                SettingsRow(icon: "gamecontroller.fill", color: .green, title: "Hồ sơ game", value: game.isEmpty ? "Chưa chọn game" : game)
                            }
                        }

                        VStack(alignment: .leading, spacing: 8) {
                            Text("Thông tin")
                                .font(.system(size: 13, weight: .semibold))
                                .foregroundStyle(SettingsPalette.muted)
                                .padding(.horizontal, 12)
                            settingsGroup {
                                NavigationLink {
                                    AboutSettingsView()
                                } label: {
                                    SettingsRow(icon: "doc.text", color: .gray, title: "Giấy phép mã nguồn mở", value: "")
                                }
                            }
                        }
                        Text("Một số tính năng như Apple Intelligence, thông báo đẩy và nhật ký lỗi chưa được tích hợp trong bản iOS này nên không hiển thị.")
                            .font(.system(size: 12))
                            .foregroundStyle(SettingsPalette.muted)
                            .fixedSize(horizontal: false, vertical: true)
                            .padding(.horizontal, 12)
                    }
                    .padding(.horizontal, 20)
                    .padding(.bottom, 34)
                    .frame(maxWidth: 620)
                    .frame(maxWidth: .infinity)
                }
                .scrollIndicators(.hidden)
            }
            .toolbar {
                ToolbarItem(placement: .topBarTrailing) {
                    Button("Xong") { dismiss() }
                        .fontWeight(.semibold)
                        .tint(SettingsPalette.gold)
                }
            }
            .toolbarBackground(SettingsPalette.background, for: .navigationBar)
            .toolbarBackground(.visible, for: .navigationBar)
        }
        .preferredColorScheme(.dark)
    }

    private var settingsDivider: some View {
        Rectangle().fill(SettingsPalette.divider).frame(height: 1).padding(.leading, 58)
    }

    private func settingsGroup<Content: View>(@ViewBuilder content: () -> Content) -> some View {
        VStack(spacing: 0, content: content)
            .padding(.horizontal, 15)
            .background(SettingsPalette.card, in: RoundedRectangle(cornerRadius: 22))
    }
}

private struct SettingsRow: View {
    let icon: String
    let color: Color
    let title: String
    let value: String

    var body: some View {
        HStack(spacing: 14) {
            Image(systemName: icon)
                .font(.system(size: 17, weight: .semibold))
                .foregroundStyle(.white)
                .frame(width: 42, height: 42)
                .background(color.gradient, in: RoundedRectangle(cornerRadius: 12))
            Text(title)
                .font(.system(size: 16, weight: .medium))
                .foregroundStyle(.white)
            Spacer(minLength: 8)
            if !value.isEmpty {
                Text(value)
                    .font(.system(size: 14))
                    .foregroundStyle(SettingsPalette.muted)
                    .lineLimit(1)
                    .truncationMode(.tail)
            }
            Image(systemName: "chevron.right")
                .font(.system(size: 13, weight: .semibold))
                .foregroundStyle(SettingsPalette.muted)
        }
        .padding(.vertical, 13)
        .contentShape(Rectangle())
    }
}

private struct TranslationSettingsView: View {
    @Binding var keys: String
    let onSave: () -> Void
    @State private var reveal = false
    @State private var saved = false

    var body: some View {
        Form {
            Section {
                Text("Google Gemini")
                Text("Khóa API được lưu trong Keychain trên iPhone. Có thể nhập nhiều khóa, phân cách bằng dấu phẩy hoặc xuống dòng.")
                    .font(.footnote)
                    .foregroundStyle(.secondary)
                if reveal {
                    TextEditor(text: $keys)
                        .frame(minHeight: 110)
                        .textInputAutocapitalization(.never)
                        .autocorrectionDisabled()
                } else {
                    SecureField("Nhập khóa Gemini", text: $keys)
                        .textInputAutocapitalization(.never)
                        .autocorrectionDisabled()
                }
                Button(reveal ? "Ẩn khóa" : "Hiện khóa") { reveal.toggle() }
                Button {
                    onSave()
                    saved = true
                } label: {
                    Label(saved ? "Đã lưu an toàn" : "Lưu khóa", systemImage: saved ? "checkmark.shield" : "key.fill")
                }
            } header: {
                Text("Khóa Gemini")
            } footer: {
                Text("Không chia sẻ khóa API với người khác. Không có mục Apple Intelligence trong bộ dịch của bản này.")
            }
        }
        .navigationTitle("Cách dịch")
        .navigationBarTitleDisplayMode(.inline)
        .tint(SettingsPalette.gold)
    }
}

private struct GameProfileSettingsView: View {
    @Binding var game: String
    @Binding var originalLanguage: String

    var body: some View {
        Form {
            Section("Hồ sơ") {
                TextField("Tên game", text: $game)
                Picker("Ngôn ngữ gốc", selection: $originalLanguage) {
                    ForEach(["Tự nhận diện", "Tiếng Anh", "Tiếng Nhật", "Tiếng Trung", "Tiếng Hàn"], id: \.self) {
                        Text($0)
                    }
                }
            }
            Section {
                Text("Tên game và ngôn ngữ gốc được gửi kèm yêu cầu dịch ảnh để AI hiểu ngữ cảnh.")
                    .font(.footnote)
                    .foregroundStyle(.secondary)
            }
        }
        .navigationTitle("Hồ sơ game")
        .navigationBarTitleDisplayMode(.inline)
        .tint(SettingsPalette.gold)
    }
}

private struct SubtitleSettingsView: View {
    @Binding var tvSize: Double
    @Binding var tvSpeak: Bool

    var body: some View {
        Form {
            Section("Phụ đề trên TV") {
                HStack {
                    Text("Cỡ chữ")
                    Spacer()
                    Text("\(Int(tvSize))")
                        .foregroundStyle(.secondary)
                }
                Slider(value: $tvSize, in: 14...80, step: 1)
                Toggle("Đọc bằng loa TV", isOn: $tvSpeak)
            }
            Section {
                Text("Các thiết lập này áp dụng cho phụ đề gửi đến TV đã ghép nối. Bản iOS hiện chưa có lớp phủ phụ đề trực tiếp trên ứng dụng khác.")
                    .font(.footnote)
                    .foregroundStyle(.secondary)
            }
        }
        .navigationTitle("Phụ đề")
        .navigationBarTitleDisplayMode(.inline)
        .tint(SettingsPalette.gold)
    }
}

private struct VoiceSettingsView: View {
    @State private var synthesizer = AVSpeechSynthesizer()

    var body: some View {
        Form {
            Section("Giọng đọc") {
                HStack {
                    Label("Giọng hệ thống iOS", systemImage: "waveform")
                    Spacer()
                    Image(systemName: "checkmark").foregroundStyle(SettingsPalette.gold)
                }
                Button("Nghe thử") {
                    synthesizer.stopSpeaking(at: .immediate)
                    let utterance = AVSpeechUtterance(string: "Xin chào, đây là giọng đọc thử của Dich Game.")
                    utterance.voice = AVSpeechSynthesisVoice(language: "vi-VN")
                    utterance.rate = 0.48
                    synthesizer.speak(utterance)
                }
            }
            Section {
                Text("Bản iOS hiện dùng giọng đọc tiếng Việt có sẵn trên thiết bị. Chưa có lựa chọn giọng AI tải thêm.")
                    .font(.footnote)
                    .foregroundStyle(.secondary)
            }
        }
        .navigationTitle("Giọng đọc")
        .navigationBarTitleDisplayMode(.inline)
        .tint(SettingsPalette.gold)
    }
}

private struct AboutSettingsView: View {
    var body: some View {
        List {
            Section("Dich Game") {
                LabeledContent("Ứng dụng", value: "Dich Game")
                LabeledContent("Nền tảng", value: "iOS")
                Link(destination: URL(string: "https://github.com/temu838655-dev/PS5-Translator")!) {
                    Label("Mã nguồn trên GitHub", systemImage: "chevron.left.forwardslash.chevron.right")
                }
            }
        }
        .navigationTitle("Giấy phép mã nguồn mở")
        .navigationBarTitleDisplayMode(.inline)
        .tint(SettingsPalette.gold)
    }
}
