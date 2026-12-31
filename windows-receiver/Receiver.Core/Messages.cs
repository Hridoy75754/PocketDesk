namespace Receiver.Core;

public enum MouseButton { Left, Right, Middle }

public abstract record Message;
public sealed record MoveMessage(int Dx, int Dy) : Message;
public sealed record ButtonMessage(MouseButton Button, bool Down) : Message;
/// <summary>Wheel units (120 = one notch). Positive Dy scrolls up, positive Dx scrolls right.</summary>
public sealed record ScrollMessage(int Dx, int Dy) : Message;
public sealed record TextMessage(string Text) : Message;
public sealed record KeyMessage(Key Key, KeyMods Mods) : Message;

public enum Key { Enter, Backspace, Tab, Escape, Delete, Left, Right, Up, Down, Home, End, A, C, V, X, Z }

[Flags]
public enum KeyMods { None = 0, Ctrl = 1, Shift = 2 }
