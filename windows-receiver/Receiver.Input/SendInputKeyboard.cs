using System.Runtime.InteropServices;
using Receiver.Core;

namespace Receiver.Input;

/// <summary>
/// Text is injected as Unicode code units (KEYEVENTF_UNICODE), so the PC keyboard
/// layout does not matter. Line breaks and tabs are sent as real keys.
/// </summary>
public sealed class SendInputKeyboard : IKeyboardInput
{
    private const uint InputKeyboard = 1;
    private const uint Extended = 0x0001, Up = 0x0002, Unicode = 0x0004;
    private const ushort Shift = 0x10, Control = 0x11;

    // Some apps (Windows 11 Notepad among them) lose or reorder characters that
    // arrive in one burst, so text goes in one character at a time with a pause.
    [DllImport("winmm.dll")] private static extern uint timeBeginPeriod(uint milliseconds);
    private static bool _fineTimer;

    public void Text(string text)
    {
        var inputs = BuildText(text);
        var start = 0;
        while (start < inputs.Length)
        {
            // Down and up of one character; four events keep a surrogate pair together.
            var length = char.IsHighSurrogate((char)inputs[start].Data.Keyboard.Scan) ? 4 : 2;
            length = Math.Min(length, inputs.Length - start);
            Native.Send(inputs[start..(start + length)]);
            start += length;
            Pause();
        }
    }

    public void Press(Key key, KeyMods mods)
    {
        Native.Send(BuildKey(key, mods));
        Pause();
    }

    private static void Pause()
    {
        if (!_fineTimer)
        {
            _ = timeBeginPeriod(1);
            _fineTimer = true;
        }
        Thread.Sleep(3);
    }

    public static Native.Input[] BuildText(string text)
    {
        var inputs = new List<Native.Input>(text.Length * 2);
        foreach (var c in text.Replace("\r\n", "\n").Replace('\r', '\n'))
        {
            if (c == '\n') inputs.AddRange(BuildKey(Key.Enter, KeyMods.None));
            else if (c == '\t') inputs.AddRange(BuildKey(Key.Tab, KeyMods.None));
            else
            {
                inputs.Add(Make(0, c, Unicode));
                inputs.Add(Make(0, c, Unicode | Up));
            }
        }
        return [.. inputs];
    }

    public static Native.Input[] BuildKey(Key key, KeyMods mods)
    {
        var (code, flags) = key switch
        {
            Key.Enter => (0x0D, 0u),
            Key.Backspace => (0x08, 0u),
            Key.Tab => (0x09, 0u),
            Key.Escape => (0x1B, 0u),
            Key.Delete => (0x2E, Extended),
            Key.Left => (0x25, Extended),
            Key.Up => (0x26, Extended),
            Key.Right => (0x27, Extended),
            Key.Down => (0x28, Extended),
            Key.Home => (0x24, Extended),
            Key.End => (0x23, Extended),
            Key.A => (0x41, 0u),
            Key.C => (0x43, 0u),
            Key.V => (0x56, 0u),
            Key.X => (0x58, 0u),
            Key.Z => (0x5A, 0u),
            _ => throw new ArgumentOutOfRangeException(nameof(key)),
        };

        List<ushort> modifiers = [];
        if (mods.HasFlag(KeyMods.Ctrl)) modifiers.Add(Control);
        if (mods.HasFlag(KeyMods.Shift)) modifiers.Add(Shift);

        // One batch, so a modifier cannot be left held between calls.
        return
        [
            .. modifiers.Select(m => Make(m, 0, 0)),
            Make((ushort)code, 0, flags),
            Make((ushort)code, 0, flags | Up),
            .. Enumerable.Reverse(modifiers).Select(m => Make(m, 0, Up)),
        ];
    }

    private static Native.Input Make(ushort virtualKey, ushort scan, uint flags) => new()
    {
        Type = InputKeyboard,
        Data = new() { Keyboard = new() { VirtualKey = virtualKey, Scan = scan, Flags = flags } },
    };
}
