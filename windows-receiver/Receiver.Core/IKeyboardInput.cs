namespace Receiver.Core;

public interface IKeyboardInput
{
    void Text(string text);
    void Press(Key key, KeyMods mods);
}
