namespace Receiver.Core;

public interface IMouseInput
{
    void Move(int dx, int dy);
    void Button(MouseButton button, bool down);
    void Scroll(int dx, int dy);
}
