using System.IO;
using System.Security.Cryptography;
using System.Text;
using System.Text.RegularExpressions;

namespace DichGame.Windows;

internal static class KeyStore
{
    private static readonly string StoreFile = Path.Combine(
        Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData),
        "DichGame", "gemini.keys");

    private static readonly Regex ControlChars = new(@"[\u0000-\u001F\u007F]", RegexOptions.Compiled);

    public static string[] NormalizeKeys(string? rawKeys)
    {
        if (string.IsNullOrWhiteSpace(rawKeys)) return Array.Empty<string>();
        var seen = new HashSet<string>(StringComparer.Ordinal);
        var list = new List<string>();
        foreach (string part in Regex.Split(rawKeys, @"[\r\n,;]+"))
        {
            string cleaned = Regex.Replace(ControlChars.Replace(part, ""), @"\s+", "").Trim();
            if (cleaned.Length > 0 && seen.Add(cleaned)) list.Add(cleaned);
        }
        return list.ToArray();
    }

    public static void Save(string keys)
    {
        string normalized = string.Join("\n", NormalizeKeys(keys));
        Directory.CreateDirectory(Path.GetDirectoryName(StoreFile)!);
        byte[] bytes = ProtectedData.Protect(Encoding.UTF8.GetBytes(normalized), null, DataProtectionScope.CurrentUser);
        File.WriteAllBytes(StoreFile, bytes);
    }

    public static string Load()
    {
        try
        {
            if (!File.Exists(StoreFile)) return "";
            byte[] bytes = ProtectedData.Unprotect(File.ReadAllBytes(StoreFile), null, DataProtectionScope.CurrentUser);
            return string.Join("\n", NormalizeKeys(Encoding.UTF8.GetString(bytes)));
        }
        catch (CryptographicException) { return ""; }
        catch (IOException) { return ""; }
    }
}
