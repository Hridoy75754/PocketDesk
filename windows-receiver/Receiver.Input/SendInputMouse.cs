using System.ComponentModel;
using System.Runtime.InteropServices;
using Receiver.Core;

namespace Receiver.Input;

/// <summary>
/// Mouse injection through Win32 SendInput. Input aimed at elevated windows is
/// blocked by Windows without any error being reported.
/// </summary>
public sealed class SendInputMouse : IMouseInput
{
    private const uint InputMouse = 0;

    public const uint MoveFlag = 0x0001;
    public const uint LeftDown = 0x0002, LeftUp = 0x0004;
    public const uint RightDown = 0x0008, RightUp = 0x0010;
    public const uint MiddleDown = 0x0020, MiddleUp = 0x0040;
    public const uint Wheel = 0x0800, HorizontalWheel = 0x1000;

    [StructLayout(LayoutKind.Sequential)]
    public struct MouseData
    {
        public int Dx;
        public int Dy;
        public int Data;
        public uint Flags;
        public uint Time;
        public nint ExtraInfo;
    }

    // MOUSEINPUT is the largest member of the native union, so this size is correct.
    [StructLayout(LayoutKind.Sequential)]
    public struct Input
    {
        public uint Type;
        public MouseData Mouse;
    }

    [DllImport("user32.dll", SetLastError = true)]
    private static extern uint SendInput(uint count, [In] Input[] inputs, int size);

    public void Move(int dx, int dy) => Send(MoveFlag, dx, dy);

    public void Button(MouseButton button, bool down) => Send(ButtonFlag(button, down));

    public void Scroll(int dx, int dy)
    {
        if (dy != 0) Send(Wheel, data: dy);
        if (dx != 0) Send(HorizontalWheel, data: dx);
    }

    public static uint ButtonFlag(MouseButton button, bool down) => button switch
    {
        MouseButton.Left => down ? LeftDown : LeftUp,
        MouseButton.Right => down ? RightDown : RightUp,
        MouseButton.Middle => down ? MiddleDown : MiddleUp,
        _ => throw new ArgumentOutOfRangeException(nameof(button)),
    };

    private static void Send(uint flags, int dx = 0, int dy = 0, int data = 0)
    {
        Input[] inputs = [new Input { Type = InputMouse, Mouse = new MouseData { Dx = dx, Dy = dy, Data = data, Flags = flags } }];
        if (SendInput(1, inputs, Marshal.SizeOf<Input>()) != 1)
            throw new Win32Exception(Marshal.GetLastWin32Error(), "SendInput failed");
    }
}
