namespace Receiver.Core;

/// <summary>Applies messages in order and tracks held buttons so none stays stuck.</summary>
public sealed class InputSession(IMouseInput input, IKeyboardInput keyboard) : IDisposable
{
    private readonly HashSet<MouseButton> _held = [];
    private readonly Lock _gate = new();

    public void Apply(Message message)
    {
        lock (_gate)
        {
            switch (message)
            {
                case TextMessage t:
                    keyboard.Text(t.Text);
                    break;
                case KeyMessage k:
                    keyboard.Press(k.Key, k.Mods);
                    break;
                case MoveMessage m when m.Dx != 0 || m.Dy != 0:
                    input.Move(m.Dx, m.Dy);
                    break;
                case ScrollMessage s when s.Dx != 0 || s.Dy != 0:
                    input.Scroll(s.Dx, s.Dy);
                    break;
                case ButtonMessage { Down: true } b when !_held.Contains(b.Button):
                    input.Button(b.Button, true);
                    _held.Add(b.Button);
                    break;
                case ButtonMessage { Down: false } b when _held.Contains(b.Button):
                    input.Button(b.Button, false);
                    _held.Remove(b.Button);
                    break;
            }
        }
    }

    public void ReleaseAll()
    {
        lock (_gate)
        {
            foreach (var button in _held) input.Button(button, false);
            _held.Clear();
        }
    }

    public void Dispose() => ReleaseAll();
}
