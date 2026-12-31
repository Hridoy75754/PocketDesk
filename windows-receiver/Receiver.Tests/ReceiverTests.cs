using System.Runtime.InteropServices;
using System.Text.Json;
using Receiver.Core;
using Receiver.Input;

namespace Receiver.Tests;

public class ReceiverTests
{
    private sealed class FakeMouse : IMouseInput
    {
        public List<string> Calls { get; } = [];
        public void Move(int dx, int dy) => Calls.Add($"move {dx} {dy}");
        public void Button(MouseButton button, bool down) => Calls.Add($"button {button} {down}");
        public void Scroll(int dx, int dy) => Calls.Add($"scroll {dx} {dy}");
    }

    private static JsonElement Vectors() =>
        JsonDocument.Parse(File.ReadAllText(Path.Combine(AppContext.BaseDirectory, "test-vectors.json"))).RootElement;

    [Fact]
    public void ValidVectorsReachTheInput()
    {
        foreach (var v in Vectors().GetProperty("valid").EnumerateArray())
        {
            var mouse = new FakeMouse();
            var session = new MouseSession(mouse);
            Assert.True(ProtocolParser.TryParse(v.GetProperty("json").GetString()!, out var message, out var error), error);
            session.Apply(message!);
            Assert.Equal(v.GetProperty("call").GetString(), Assert.Single(mouse.Calls));
        }
    }

    [Fact]
    public void InvalidVectorsAreRejected()
    {
        foreach (var v in Vectors().GetProperty("invalid").EnumerateArray())
            Assert.False(ProtocolParser.TryParse(v.GetString()!, out _, out _), v.GetString());
    }

    [Fact]
    public void OversizedMessageIsRejected() =>
        Assert.False(ProtocolParser.TryParse(new string(' ', ProtocolParser.MaxLength + 1), out _, out _));

    [Fact]
    public void RepeatedOrUnmatchedButtonEventsAreIgnored()
    {
        var mouse = new FakeMouse();
        var session = new MouseSession(mouse);
        session.Apply(new ButtonMessage(MouseButton.Left, false));
        session.Apply(new ButtonMessage(MouseButton.Left, true));
        session.Apply(new ButtonMessage(MouseButton.Left, true));
        Assert.Equal(["button Left True"], mouse.Calls);
    }

    [Fact]
    public void DisposeReleasesHeldButtons()
    {
        var mouse = new FakeMouse();
        using (var session = new MouseSession(mouse))
            session.Apply(new ButtonMessage(MouseButton.Left, true));
        Assert.Equal(["button Left True", "button Left False"], mouse.Calls);
    }

    [Fact]
    public void NativeStructMatchesWin32Size() =>
        Assert.Equal(IntPtr.Size == 8 ? 40 : 28, Marshal.SizeOf<SendInputMouse.Input>());
}
