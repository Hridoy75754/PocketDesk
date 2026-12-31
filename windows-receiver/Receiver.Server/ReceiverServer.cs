using System.ComponentModel;
using System.Net;
using System.Net.Sockets;
using System.Net.WebSockets;
using System.Security.Cryptography.X509Certificates;
using System.Text;
using System.Text.Json;
using Microsoft.AspNetCore.Builder;
using Microsoft.AspNetCore.Hosting;
using Microsoft.AspNetCore.Hosting.Server;
using Microsoft.AspNetCore.Hosting.Server.Features;
using Microsoft.AspNetCore.Http;
using Microsoft.Extensions.DependencyInjection;
using Microsoft.Extensions.Logging;
using Receiver.Core;

namespace Receiver.Server;

/// <summary>TLS WebSocket endpoint. Nothing is injected before the phone authenticates.</summary>
public sealed class ReceiverServer(Pairing pairing, X509Certificate2 certificate, Func<InputSession> sessions, Action<string> log, Func<IAudioSink?>? audio = null)
{
    private const int MaxBytes = 8192;
    private const int MaxMessagesPerSecond = 2000;
    private WebApplication? _app;

    public int Port { get; private set; }

    public async Task StartAsync(int port)
    {
        var builder = WebApplication.CreateSlimBuilder();
        builder.Logging.ClearProviders();
        builder.WebHost.UseKestrelHttpsConfiguration();
        builder.WebHost.ConfigureKestrel(k => k.ListenAnyIP(port, o => o.UseHttps(certificate)));
        var app = builder.Build();
        app.UseWebSockets(new WebSocketOptions
        {
            KeepAliveInterval = TimeSpan.FromSeconds(5),
            KeepAliveTimeout = TimeSpan.FromSeconds(10),
        });
        app.Map("/ws", HandleAsync);
        await app.StartAsync();
        var address = app.Services.GetRequiredService<IServer>().Features.Get<IServerAddressesFeature>()!.Addresses.First();
        Port = new Uri(address.Replace("[::]", "localhost")).Port;
        _app = app;
    }

    public Task StopAsync() => _app?.StopAsync(new CancellationTokenSource(2000).Token) ?? Task.CompletedTask;

    public static bool IsPrivate(IPAddress address)
    {
        if (address.IsIPv4MappedToIPv6) address = address.MapToIPv4();
        if (IPAddress.IsLoopback(address)) return true;
        if (address.AddressFamily == AddressFamily.InterNetworkV6)
            return address.IsIPv6LinkLocal || address.IsIPv6UniqueLocal;
        var b = address.GetAddressBytes();
        return b[0] == 10 || (b[0] == 172 && b[1] is >= 16 and <= 31)
            || (b[0] == 192 && b[1] == 168) || (b[0] == 169 && b[1] == 254);
    }

    private async Task HandleAsync(HttpContext context)
    {
        var remote = context.Connection.RemoteIpAddress;
        // Browsers send Origin; the app does not. This keeps web pages out.
        if (remote is null || !IsPrivate(remote) || context.Request.Headers.ContainsKey("Origin")
            || !context.WebSockets.IsWebSocketRequest)
        {
            context.Response.StatusCode = StatusCodes.Status403Forbidden;
            return;
        }

        using var socket = await context.WebSockets.AcceptWebSocketAsync();
        try
        {
            if (await AuthenticateAsync(socket, context.RequestAborted))
            {
                log($"Phone connected: {remote}");
                using var session = sessions();
                await PumpAsync(socket, session, context.RequestAborted);
                log("Phone disconnected.");
            }
        }
        catch (Exception e) when (e is WebSocketException or OperationCanceledException or IOException)
        {
            log("Connection lost.");
        }
    }

    private async Task<bool> AuthenticateAsync(WebSocket socket, CancellationToken aborted)
    {
        using var timeout = CancellationTokenSource.CreateLinkedTokenSource(aborted);
        timeout.CancelAfter(TimeSpan.FromSeconds(10));
        var (json, _) = await ReadAsync(socket, timeout.Token);
        if (json is null) return false;

        try
        {
            using var doc = JsonDocument.Parse(json);
            var root = doc.RootElement;
            string Field(string name) => root.GetProperty(name).GetString() ?? "";
            if (root.GetProperty("v").GetInt32() == 1)
            {
                if (Field("t") == "hello" && pairing.IsTrusted(Field("deviceId"), Field("token")))
                {
                    await SendAsync(socket, new { t = "welcome", v = 1 }, aborted);
                    return true;
                }
                if (Field("t") == "pair" && pairing.TryPair(Field("code"), Field("deviceName")) is { } device)
                {
                    log("New phone paired.");
                    await SendAsync(socket, new { t = "paired", v = 1, deviceId = device.Id, token = device.Token }, aborted);
                    return true;
                }
            }
        }
        catch (Exception e) when (e is JsonException or KeyNotFoundException or InvalidOperationException or FormatException) { }

        await SendAsync(socket, new { t = "error", reason = "unauthorized" }, aborted);
        await socket.CloseOutputAsync(WebSocketCloseStatus.PolicyViolation, "unauthorized", aborted);
        return false;
    }

    private async Task PumpAsync(WebSocket socket, InputSession session, CancellationToken aborted)
    {
        var window = Environment.TickCount64;
        var count = 0;
        IAudioSink? speaker = null;
        try
        {
            while (await ReadAsync(socket, aborted) is var (json, pcm) && (json is not null || pcm is not null))
            {
                if (Environment.TickCount64 - window >= 1000) (window, count) = (Environment.TickCount64, 0);
                if (++count > MaxMessagesPerSecond) continue;

                if (pcm is not null)
                {
                    // 16-bit samples; the phone sends 20 ms (1920 bytes) per frame.
                    if (pcm.Length % 2 == 0) (speaker ??= audio?.Invoke())?.Write(pcm);
                    continue;
                }
                if (IsMicOff(json!))
                {
                    speaker?.Dispose();
                    speaker = null;
                    continue;
                }

            if (TryPing(json!, out var ping))
            {
                await SendAsync(socket, new { t = "pong", id = ping }, aborted);
            }
            else if (ProtocolParser.TryParse(json!, out var message, out var error))
            {
                try { session.Apply(message!); }
                catch (Win32Exception e)
                {
                    log(e.Message);
                    await SendAsync(socket, new { t = "error", reason = "injection failed" }, aborted);
                }
            }
            else
            {
                await SendAsync(socket, new { t = "error", reason = error }, aborted);
            }
        }
        }
        finally
        {
            speaker?.Dispose();
        }
    }

    private static bool IsMicOff(string json)
    {
        try
        {
            using var doc = JsonDocument.Parse(json);
            var root = doc.RootElement;
            return root.ValueKind == JsonValueKind.Object && root.TryGetProperty("t", out var t)
                && t.ValueKind == JsonValueKind.String && t.GetString() == "mic"
                && root.TryGetProperty("on", out var on) && on.ValueKind == JsonValueKind.False;
        }
        catch (JsonException) { return false; }
    }

    private static bool TryPing(string json, out long id)
    {
        id = 0;
        try
        {
            using var doc = JsonDocument.Parse(json);
            var root = doc.RootElement;
            return root.ValueKind == JsonValueKind.Object && root.TryGetProperty("t", out var t)
                && t.ValueKind == JsonValueKind.String && t.GetString() == "ping"
                && root.TryGetProperty("id", out var p) && p.ValueKind == JsonValueKind.Number && p.TryGetInt64(out id);
        }
        catch (JsonException) { return false; }
    }

    /// <summary>Returns (null, null) when the peer closes or sends something oversized.</summary>
    private static async Task<(string? Json, byte[]? Audio)> ReadAsync(WebSocket socket, CancellationToken token)
    {
        var buffer = new byte[MaxBytes];
        var length = 0;
        while (true)
        {
            var result = await socket.ReceiveAsync(buffer.AsMemory(length), token);
            if (result.MessageType == WebSocketMessageType.Close) return (null, null);
            length += result.Count;
            if (result.EndOfMessage)
            {
                return result.MessageType == WebSocketMessageType.Text
                    ? (Encoding.UTF8.GetString(buffer, 0, length), null)
                    : (null, buffer[..length]);
            }
            if (length == buffer.Length) return (null, null);
        }
    }

    private static Task SendAsync(WebSocket socket, object message, CancellationToken token) =>
        socket.SendAsync(JsonSerializer.SerializeToUtf8Bytes(message), WebSocketMessageType.Text, true, token);
}
