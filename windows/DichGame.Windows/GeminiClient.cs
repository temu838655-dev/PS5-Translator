using System.Collections.Concurrent;
using System.Net;
using System.Net.Http;
using System.Text;
using System.Text.Json;
using System.Text.RegularExpressions;

namespace DichGame.Windows;

internal static class GeminiClient
{
    private static readonly HttpClient Client = new() { Timeout = TimeSpan.FromSeconds(55) };
    private const string Endpoint = "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent";
    private static readonly TimeSpan DefaultCooldown = TimeSpan.FromSeconds(60);

    private static readonly ConcurrentDictionary<string, DateTimeOffset> CooldownUntil = new(StringComparer.Ordinal);
    private static readonly ConcurrentDictionary<string, byte> InvalidKeys = new(StringComparer.Ordinal);

    private static readonly Regex RetryDelayRegex = new(@"""retryDelay""\s*:\s*""([0-9]+(?:\.[0-9]+)?)s""", RegexOptions.Compiled);
    private static readonly Regex SecretKeyRegex = new(@"AIza[0-9A-Za-z_\-]{10,}", RegexOptions.Compiled);
    private static readonly Regex ControlCharsRegex = new(@"[\u0000-\u0008\u000B\u000C\u000E-\u001F\u007F]", RegexOptions.Compiled);

    public static void ResetKeyStates()
    {
        CooldownUntil.Clear();
        InvalidKeys.Clear();
    }

    private static string SanitizeText(string? input)
    {
        if (string.IsNullOrEmpty(input)) return "";
        string stripped = ControlCharsRegex.Replace(input, "");
        var sb = new StringBuilder(stripped.Length);
        for (int i = 0; i < stripped.Length; i++)
        {
            char c = stripped[i];
            if (char.IsHighSurrogate(c))
            {
                if (i + 1 < stripped.Length && char.IsLowSurrogate(stripped[i + 1]))
                {
                    sb.Append(c);
                    sb.Append(stripped[++i]);
                }
            }
            else if (!char.IsLowSurrogate(c))
            {
                sb.Append(c);
            }
        }
        return sb.ToString().Trim();
    }

    private static string MaskKey(string key, int index)
    {
        string tail = key.Length <= 4 ? "...****" : "..." + key[^4..];
        return $"Gemini #{index} ({tail})";
    }

    private static string ScrubSecrets(string text) =>
        SecretKeyRegex.Replace(text, "AIza***");

    private static bool IsBadKey(HttpStatusCode status, string body)
    {
        int code = (int)status;
        if (code == 401) return true;
        if (code != 400 && code != 403) return false;
        string lower = body.ToLowerInvariant();
        return lower.Contains("api_key_invalid") ||
               lower.Contains("api key not valid") ||
               lower.Contains("invalid api key") ||
               lower.Contains("api key expired") ||
               lower.Contains("api key was reported") ||
               lower.Contains("leaked") ||
               lower.Contains("suspended") ||
               lower.Contains("unauthenticated");
    }

    private static bool IsDailyQuota(string body)
    {
        string lower = body.ToLowerInvariant();
        return lower.Contains("perday") ||
               lower.Contains("per_day") ||
               lower.Contains("daily") ||
               lower.Contains("requestsperday");
    }

    private static TimeSpan ResolveCooldown(HttpResponseMessage response, string body, DateTimeOffset now)
    {
        if (IsDailyQuota(body))
        {
            try
            {
                var pt = TimeZoneInfo.FindSystemTimeZoneById("Pacific Standard Time");
                var local = TimeZoneInfo.ConvertTime(now, pt);
                var nextMidnight = new DateTimeOffset(local.Date.AddDays(1).AddMinutes(1), pt.GetUtcOffset(local.Date.AddDays(1)));
                var diff = nextMidnight - now;
                if (diff > TimeSpan.FromMinutes(1)) return diff;
            }
            catch { }
            return TimeSpan.FromHours(12);
        }

        if (response.Headers.RetryAfter?.Delta is TimeSpan delta && delta > TimeSpan.Zero)
            return delta < TimeSpan.FromSeconds(1) ? TimeSpan.FromSeconds(1) : (delta > TimeSpan.FromMinutes(10) ? TimeSpan.FromMinutes(10) : delta);

        var match = RetryDelayRegex.Match(body);
        if (match.Success && double.TryParse(match.Groups[1].Value, System.Globalization.CultureInfo.InvariantCulture, out double sec) && sec > 0)
        {
            var parsed = TimeSpan.FromSeconds(sec);
            return parsed < TimeSpan.FromSeconds(1) ? TimeSpan.FromSeconds(1) : (parsed > TimeSpan.FromMinutes(10) ? TimeSpan.FromMinutes(10) : parsed);
        }

        return DefaultCooldown;
    }

    public static async Task<string> TranslateAsync(byte[] jpeg, string game, string language, string rawKeys)
    {
        var keys = KeyStore.NormalizeKeys(rawKeys);
        if (keys.Length == 0) throw new InvalidOperationException("Cần thêm ít nhất một khóa Gemini.");

        string safeGame = SanitizeText(game);
        string safeLang = SanitizeText(language);
        var prompt = $"""
            Bạn là biên dịch viên game sang tiếng Việt. Tên game: {safeGame}.
            Ngôn ngữ gốc: {safeLang}. Hãy đọc các dòng chữ thật trong ảnh chụp game.
            Ưu tiên phụ đề, hội thoại, menu và hướng dẫn có thể thấy rõ.
            Dịch sang tiếng Việt tự nhiên, chính xác theo ngữ cảnh game; giữ nguyên tên riêng.
            Không tự tưởng tượng chữ không nhìn thấy. Chỉ trả lại bản dịch tiếng Việt.
            Nếu không có chữ game cần dịch, trả lời: Không tìm thấy chữ cần dịch.
            """;
        string encodedImage = Convert.ToBase64String(jpeg);
        var json = JsonSerializer.Serialize(new
        {
            contents = new[] { new {
                parts = new object[] {
                    new { text = prompt },
                    new { inline_data = new { mime_type = "image/jpeg", data = encodedImage } }
                }
            }},
            generationConfig = new { temperature = 0.15 }
        });

        string lastError = "Tất cả khóa Gemini hiện đang tạm nghỉ hoặc không khả dụng.";
        DateTimeOffset now = DateTimeOffset.UtcNow;

        for (int i = 0; i < keys.Length; i++)
        {
            string key = keys[i];
            if (InvalidKeys.ContainsKey(key)) continue;
            if (CooldownUntil.TryGetValue(key, out var until) && until > now) continue;

            using var request = new HttpRequestMessage(HttpMethod.Post, Endpoint);
            request.Headers.Add("x-goog-api-key", key);
            request.Content = new StringContent(json, Encoding.UTF8, "application/json");

            HttpResponseMessage response;
            string text;
            try
            {
                response = await Client.SendAsync(request);
                text = await response.Content.ReadAsStringAsync();
            }
            catch (Exception ex) when (ex is HttpRequestException || ex is TaskCanceledException)
            {
                lastError = $"{MaskKey(key, i + 1)} lỗi mạng/quá thời gian: {ScrubSecrets(ex.Message)}";
                continue;
            }

            using (response)
            {
                if (!response.IsSuccessStatusCode)
                {
                    string snippet = ScrubSecrets(text[..Math.Min(text.Length, 230)]);
                    string msg = $"{MaskKey(key, i + 1)} HTTP {(int)response.StatusCode}: {snippet}";

                    if (response.StatusCode == HttpStatusCode.TooManyRequests)
                    {
                        var wait = ResolveCooldown(response, text, DateTimeOffset.UtcNow);
                        CooldownUntil[key] = DateTimeOffset.UtcNow + wait;
                        lastError = msg;
                        continue;
                    }

                    if (IsBadKey(response.StatusCode, text))
                    {
                        InvalidKeys[key] = 1;
                        lastError = msg;
                        continue;
                    }

                    // 400 do payload/nội dung hoặc lỗi không phải do khóa: không đánh dấu hỏng khóa còn tốt.
                    throw new InvalidOperationException(msg);
                }

                CooldownUntil.TryRemove(key, out _);
                using var doc = JsonDocument.Parse(text);
                if (!doc.RootElement.TryGetProperty("candidates", out var candidates) ||
                    candidates.GetArrayLength() == 0 ||
                    !candidates[0].TryGetProperty("content", out var content) ||
                    !content.TryGetProperty("parts", out var parts))
                    throw new InvalidOperationException("Gemini không trả về bản dịch.");
                string result = string.Join("\n", parts.EnumerateArray()
                    .Where(p => p.TryGetProperty("text", out _))
                    .Select(p => p.GetProperty("text").GetString()));
                if (string.IsNullOrWhiteSpace(result))
                    throw new InvalidOperationException("Gemini không tìm thấy chữ có thể dịch.");
                return result.Trim();
            }
        }
        throw new InvalidOperationException(lastError);
    }
}
