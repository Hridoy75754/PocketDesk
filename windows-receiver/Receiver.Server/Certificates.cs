using System.Security.Cryptography;
using System.Security.Cryptography.X509Certificates;

namespace Receiver.Server;

public static class Certificates
{
    public static X509Certificate2 LoadOrCreate(string folder)
    {
        Directory.CreateDirectory(folder);
        var file = Path.Combine(folder, "receiver.pfx");
        if (!File.Exists(file))
        {
            using var key = ECDsa.Create(ECCurve.NamedCurves.nistP256);
            var request = new CertificateRequest("CN=PocketDesk", key, HashAlgorithmName.SHA256);
            using var created = request.CreateSelfSigned(DateTimeOffset.UtcNow.AddDays(-1), DateTimeOffset.UtcNow.AddYears(10));
            File.WriteAllBytes(file, created.Export(X509ContentType.Pfx));
        }
        // Loaded from PFX because Windows TLS cannot use a purely in-memory key.
        return X509CertificateLoader.LoadPkcs12FromFile(file, null);
    }

    /// <summary>First 64 bits of the SHA-256 fingerprint, as compared by the user.</summary>
    public static string ShortFingerprint(X509Certificate2 certificate) =>
        string.Join(' ', certificate.GetCertHashString(HashAlgorithmName.SHA256)[..16].Chunk(4).Select(c => new string(c)));
}
