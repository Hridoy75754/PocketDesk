using System.Security.Cryptography;
using System.Text;
using System.Text.Json;

namespace Receiver.Server;

public sealed record Device(string Id, string Name, string TokenHash);

/// <summary>One-time pairing codes and trusted devices. Only token hashes are stored.</summary>
public sealed class Pairing
{
    public const int MaxAttempts = 5;
    public static readonly TimeSpan CodeLifetime = TimeSpan.FromMinutes(2);

    private readonly Lock _gate = new();
    private readonly string _file;
    private readonly TimeProvider _time;
    private readonly List<Device> _devices;
    private string? _code;
    private DateTimeOffset _expires;
    private int _attempts;

    public Pairing(string folder, TimeProvider? time = null)
    {
        Directory.CreateDirectory(folder);
        _file = Path.Combine(folder, "devices.json");
        _time = time ?? TimeProvider.System;
        _devices = File.Exists(_file)
            ? JsonSerializer.Deserialize<List<Device>>(File.ReadAllText(_file)) ?? []
            : [];
    }

    public string NewCode()
    {
        lock (_gate)
        {
            _code = RandomNumberGenerator.GetInt32(0, 1_000_000).ToString("D6");
            _expires = _time.GetUtcNow() + CodeLifetime;
            _attempts = 0;
            return _code;
        }
    }

    public (string Id, string Token)? TryPair(string code, string name)
    {
        lock (_gate)
        {
            if (_code is null || _time.GetUtcNow() > _expires) return null;
            if (!Same(code, _code))
            {
                if (++_attempts >= MaxAttempts) _code = null;
                return null;
            }
            _code = null;
            var id = Guid.NewGuid().ToString("N");
            var token = Convert.ToHexString(RandomNumberGenerator.GetBytes(32));
            _devices.Add(new Device(id, name.Length > 60 ? name[..60] : name, Hash(token)));
            Save();
            return (id, token);
        }
    }

    public bool IsTrusted(string id, string token)
    {
        lock (_gate) return _devices.Any(d => d.Id == id && Same(d.TokenHash, Hash(token)));
    }

    public void RevokeAll()
    {
        lock (_gate)
        {
            _devices.Clear();
            Save();
        }
    }

    private void Save() => File.WriteAllText(_file, JsonSerializer.Serialize(_devices));

    private static string Hash(string token) => Convert.ToHexString(SHA256.HashData(Encoding.UTF8.GetBytes(token)));

    private static bool Same(string a, string b) =>
        CryptographicOperations.FixedTimeEquals(Encoding.UTF8.GetBytes(a), Encoding.UTF8.GetBytes(b));
}
