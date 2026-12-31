using System.Net;
using System.Net.WebSockets;
using System.Text;
using System.Text.Json;
using Receiver.Core;
using Receiver.Server;

namespace Receiver.Tests;

public class ServerTests
{
    private sealed class Recorder : IMouseInput, IKeyboardInput
    {
        public List<string> Calls { get; } = [];
        public void Move(int dx, int dy) { }
        public void Button(MouseButton button, bool down) { }
        public void Scroll(int dx, int dy) { }
        public void Text(string text) => Calls.Add(text);
        public void Press(Key key, KeyMods mods) => Calls.Add(key.ToString());
    }

    private static string TempFolder() => Directory.CreateTempSubdirectory("pocketdesk").FullName;

    private static async Task<ClientWebSocket> Connect(int port)
    {
        var client = new ClientWebSocket();
        client.Options.RemoteCertificateValidationCallback = (_, _, _, _) => true;
        await client.ConnectAsync(new Uri($"wss://localhost:{port}/ws"), CancellationToken.None);
        return client;
    }

    private static Task Send(ClientWebSocket c, object o) =>
        c.SendAsync(JsonSerializer.SerializeToUtf8Bytes(o), WebSocketMessageType.Text, true, CancellationToken.None);

    private static async Task<JsonElement> Receive(ClientWebSocket c)
    {
        var buffer = new byte[4096];
        var r = await c.ReceiveAsync(buffer, new CancellationTokenSource(5000).Token);
        return JsonDocument.Parse(Encoding.UTF8.GetString(buffer, 0, r.Count)).RootElement;
    }

    [Fact]
    public async Task PairThenReconnectAndType()
    {
        var folder = TempFolder();
        var pairing = new Pairing(folder);
        var input = new Recorder();
        var server = new ReceiverServer(pairing, Certificates.LoadOrCreate(folder), () => new InputSession(input, input), _ => { });
        await server.StartAsync(0);
        try
        {
            using var first = await Connect(server.Port);
            await Send(first, new { t = "pair", v = 1, deviceName = "test", code = pairing.NewCode() });
            var paired = await Receive(first);
            Assert.Equal("paired", paired.GetProperty("t").GetString());

            using var second = await Connect(server.Port);
            await Send(second, new
            {
                t = "hello", v = 1,
                deviceId = paired.GetProperty("deviceId").GetString(),
                token = paired.GetProperty("token").GetString(),
            });
            Assert.Equal("welcome", (await Receive(second)).GetProperty("t").GetString());
            await Send(second, new { t = "text", seq = 1, s = "আমি বাংলায় লিখছি 🇧🇩" });
            await Send(second, new { t = "ping", id = 7 });
            Assert.Equal(7, (await Receive(second)).GetProperty("id").GetInt32());
            Assert.Equal(["আমি বাংলায় লিখছি 🇧🇩"], input.Calls);
        }
        finally { await server.StopAsync(); }
    }

    private sealed class FakeSpeaker : IAudioSink
    {
        public int Bytes;
        public bool Closed;
        public void Write(byte[] pcm) => Bytes += pcm.Length;
        public void Dispose() => Closed = true;
    }

    [Fact]
    public async Task MicAudioReachesTheSpeakerAndStops()
    {
        var folder = TempFolder();
        var pairing = new Pairing(folder);
        var input = new Recorder();
        var speaker = new FakeSpeaker();
        var server = new ReceiverServer(pairing, Certificates.LoadOrCreate(folder), () => new InputSession(input, input), _ => { }, () => speaker);
        await server.StartAsync(0);
        try
        {
            using var client = await Connect(server.Port);
            await Send(client, new { t = "pair", v = 1, deviceName = "test", code = pairing.NewCode() });
            await Receive(client);
            await client.SendAsync(new byte[1920], WebSocketMessageType.Binary, true, CancellationToken.None);
            await Send(client, new { t = "mic", on = false });
            await Send(client, new { t = "ping", id = 1 });
            await Receive(client);
            Assert.Equal(1920, speaker.Bytes);
            Assert.True(speaker.Closed);
        }
        finally { await server.StopAsync(); }
    }

    [Fact]
    public async Task InputBeforeAuthenticationIsRefused()
    {
        var folder = TempFolder();
        var input = new Recorder();
        var server = new ReceiverServer(new Pairing(folder), Certificates.LoadOrCreate(folder), () => new InputSession(input, input), _ => { });
        await server.StartAsync(0);
        try
        {
            using var client = await Connect(server.Port);
            await Send(client, new { t = "text", seq = 1, s = "no" });
            Assert.Equal("error", (await Receive(client)).GetProperty("t").GetString());
            Assert.Empty(input.Calls);
        }
        finally { await server.StopAsync(); }
    }

    [Fact]
    public void CodeLocksAfterWrongAttemptsAndRevokeRemovesTrust()
    {
        var pairing = new Pairing(TempFolder());
        var code = pairing.NewCode();
        var wrong = code == "000000" ? "000001" : "000000";
        for (var i = 0; i < Pairing.MaxAttempts; i++) Assert.Null(pairing.TryPair(wrong, "x"));
        Assert.Null(pairing.TryPair(code, "x"));

        var device = pairing.TryPair(pairing.NewCode(), "x")!.Value;
        Assert.True(pairing.IsTrusted(device.Id, device.Token));
        pairing.RevokeAll();
        Assert.False(pairing.IsTrusted(device.Id, device.Token));
    }

    [Theory]
    [InlineData("192.168.1.5", true)]
    [InlineData("10.0.0.2", true)]
    [InlineData("172.31.0.1", true)]
    [InlineData("172.32.0.1", false)]
    [InlineData("8.8.8.8", false)]
    public void OnlyPrivateAddresses(string address, bool expected) =>
        Assert.Equal(expected, ReceiverServer.IsPrivate(IPAddress.Parse(address)));
}
