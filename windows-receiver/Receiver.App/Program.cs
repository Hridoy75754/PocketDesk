using System.ComponentModel;
using Receiver.Core;
using Receiver.Input;
using Receiver.Server;
using System.Net;
using System.Net.NetworkInformation;
using System.Net.Sockets;

// Console host: serves the phone by default; --test and --stdin open no port.
if (!OperatingSystem.IsWindows())
{
    Console.Error.WriteLine("This receiver runs on Windows only.");
    return 1;
}

var mouse = new SendInputMouse();
var keyboard = new SendInputKeyboard();

try
{
    if (args.Contains("--stdin"))
    {
        Console.InputEncoding = System.Text.Encoding.UTF8;
        using var session = new InputSession(mouse, keyboard);
        while (Console.ReadLine() is { } line)
        {
            if (ProtocolParser.TryParse(line, out var message, out var error)) session.Apply(message!);
            else Console.WriteLine($"rejected: {error}");
        }
    }
    else if (args.Contains("--test"))
    {
        Console.OutputEncoding = System.Text.Encoding.UTF8;
        using var session = new InputSession(mouse, keyboard);
        Console.WriteLine("1 = typing, 2 = mouse. Type a number and press Enter.");
        if (Console.ReadLine()?.Trim() == "2") Demo(session);
        else TypingDemo(session);
    }
    else
    {
        await ServeAsync(mouse, keyboard);
    }
}
catch (Win32Exception e)
{
    Console.Error.WriteLine($"{e.Message} (error {e.NativeErrorCode})");
    return 1;
}
catch (IOException e)
{
    Console.Error.WriteLine($"Could not start: {e.Message}");
    Console.ReadLine();
    return 1;
}
return 0;

static async Task ServeAsync(IMouseInput mouse, IKeyboardInput keyboard)
{
    const int port = 47800;
    var folder = Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData), "PocketDesk");
    var certificate = Certificates.LoadOrCreate(folder);
    var pairing = new Pairing(folder);
    var useCable = true;
    var server = new ReceiverServer(pairing, certificate, () => new InputSession(mouse, keyboard), Console.WriteLine, OpenSpeaker);
    await server.StartAsync(port);

    Console.WriteLine("PocketDesk receiver is running. If Windows asks, allow Private networks only.");
    Console.WriteLine("\nPC address (type one of these in the phone app):");
    foreach (var nic in NetworkInterface.GetAllNetworkInterfaces().Where(n => n.OperationalStatus == OperationalStatus.Up))
        foreach (var a in nic.GetIPProperties().UnicastAddresses)
            if (a.Address.AddressFamily == AddressFamily.InterNetwork && !IPAddress.IsLoopback(a.Address))
                Console.WriteLine($"  {a.Address}   ({nic.Name})");
    Console.WriteLine($"\nSecurity ID: {Certificates.ShortFingerprint(certificate)}");
    ShowCode();

    Console.WriteLine("\nP + Enter = new pairing code, R = forget all phones, M = mic output, Q = quit");
    while (Console.ReadLine() is { } line)
    {
        var command = line.Trim().ToUpperInvariant();
        if (command == "Q") break;
        if (command == "P") ShowCode();
        if (command == "M")
        {
            useCable = !useCable;
            Console.WriteLine(useCable ? "Mic output: virtual cable if installed." : "Mic output: speakers.");
            Console.WriteLine("Turn the phone mic off and on to apply.");
        }
        if (command == "R")
        {
            pairing.RevokeAll();
            Console.WriteLine("All phones forgotten. Restart to drop active connections.");
        }
    }
    await server.StopAsync();

    IAudioSink? OpenSpeaker()
    {
        var cable = useCable ? WaveOutSink.FindVirtualCable() : null;
        var sink = WaveOutSink.Open(cable);
        Console.WriteLine(sink is null ? "Could not open an audio device."
            : cable is null ? "Phone mic is playing on the speakers."
            : "Phone mic goes to VB-CABLE. Choose 'CABLE Output' as the microphone in your app.");
        return sink;
    }

    void ShowCode() => Console.WriteLine($"Pairing code (valid 2 minutes): {pairing.NewCode()}");
}

static void Demo(InputSession session)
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
}

static void TypingDemo(InputSession session)
{
    Countdown("Open Notepad and click inside the empty page.");
    session.Apply(new TextMessage("বাংলা: আমি বাংলায় টাইপ করছি। ক্ষ জ্ঞ ঞ্চ স্ত্র র্ক কিং\n"));
    session.Apply(new TextMessage("English: Hello, World! 123\n"));
    session.Apply(new TextMessage("Emoji: 😀 👨‍👩‍👧 🇧🇩\n"));
    // Shows how the target app deletes a Bengali conjunct and a flag.
    foreach (var sample in new[] { "Backspace 1: ক্ষ", "Backspace 2: 🇧🇩" })
    {
        session.Apply(new TextMessage(sample));
        Thread.Sleep(1000);
        session.Apply(new KeyMessage(Key.Backspace, KeyMods.None));
        session.Apply(new KeyMessage(Key.Enter, KeyMods.None));
    }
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
