using System.ComponentModel;
using Receiver.Core;
using Receiver.Input;

// Milestone 1 console host. It deliberately opens no network port.
if (!OperatingSystem.IsWindows())
{
    Console.Error.WriteLine("This receiver runs on Windows only.");
    return 1;
}

using var session = new MouseSession(new SendInputMouse());
Console.CancelKeyPress += (_, _) => session.ReleaseAll();

try
{
    if (args.Contains("--stdin"))
    {
        while (Console.ReadLine() is { } line)
        {
            if (ProtocolParser.TryParse(line, out var message, out var error)) session.Apply(message!);
            else Console.WriteLine($"rejected: {error}");
        }
    }
    else
    {
        Demo(session);
        Console.WriteLine("Done. Press Enter to close.");
        Console.ReadLine();
    }
}
catch (Win32Exception e)
{
    Console.Error.WriteLine($"{e.Message} (error {e.NativeErrorCode})");
    return 1;
}
return 0;

static void Demo(MouseSession session)
{
    Console.WriteLine("PocketDesk mouse test (Milestone 1)");
    Countdown("Put the pointer over a long web page.");
    for (var i = 0; i < 5; i++) Step(new ScrollMessage(0, -120), 200);
    for (var i = 0; i < 5; i++) Step(new ScrollMessage(0, 120), 200);

    Countdown("Put the pointer on an EMPTY part of the desktop.");
    Line(10, 0);
    Line(0, 10);
    Line(-10, 0);
    Line(0, -10);

    Click(MouseButton.Right);
    Thread.Sleep(1500);
    Line(-4, 0);
    Click(MouseButton.Left);
    Thread.Sleep(500);

    Step(new ButtonMessage(MouseButton.Left, true), 100);
    Line(6, 6);
    Thread.Sleep(800);
    Step(new ButtonMessage(MouseButton.Left, false), 0);

    void Step(Message message, int pause)
    {
        session.Apply(message);
        Thread.Sleep(pause);
    }

    void Line(int dx, int dy)
    {
        for (var i = 0; i < 30; i++) Step(new MoveMessage(dx, dy), 10);
    }

    void Click(MouseButton button)
    {
        Step(new ButtonMessage(button, true), 30);
        Step(new ButtonMessage(button, false), 0);
    }

    static void Countdown(string instruction)
    {
        Console.WriteLine(instruction);
        for (var s = 5; s > 0; s--)
        {
            Console.WriteLine($"  {s}...");
            Thread.Sleep(1000);
        }
    }
}
