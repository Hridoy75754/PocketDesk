using System.Runtime.InteropServices;
using Receiver.Core;

namespace Receiver.Input;

/// <summary>
/// Playback through winmm. Playing into a virtual cable (VB-CABLE "CABLE Input")
/// makes the audio selectable as a microphone in Windows apps.
/// </summary>
public sealed class WaveOutSink : IAudioSink
{
    private const uint Mapper = uint.MaxValue;
    private const uint Done = 1;
    private const int MaxQueued = 12; // about 240 ms; drop beyond this to limit delay
    private const int Cushion = 3; // 60 ms of silence absorbs uneven Wi-Fi arrival

    [StructLayout(LayoutKind.Sequential)]
    private struct Format
    {
        public ushort Tag, Channels;
        public uint SamplesPerSecond, BytesPerSecond;
        public ushort BlockAlign, BitsPerSample, Extra;
    }

    [StructLayout(LayoutKind.Sequential)]
    private struct Header
    {
        public nint Data;
        public uint Length, Recorded;
        public nint User;
        public uint Flags, Loops;
        public nint Next, Reserved;
    }

    [StructLayout(LayoutKind.Sequential, CharSet = CharSet.Unicode)]
    private struct Caps
    {
        public ushort Manufacturer, Product;
        public uint Version;
        [MarshalAs(UnmanagedType.ByValTStr, SizeConst = 32)] public string Name;
        public uint Formats;
        public ushort Channels, Reserved;
        public uint Support;
    }

    [DllImport("winmm.dll")] private static extern uint waveOutGetNumDevs();
    [DllImport("winmm.dll", CharSet = CharSet.Unicode)] private static extern int waveOutGetDevCapsW(nuint id, out Caps caps, int size);
    [DllImport("winmm.dll")] private static extern int waveOutOpen(out nint handle, uint id, ref Format format, nint callback, nint instance, uint flags);
    [DllImport("winmm.dll")] private static extern int waveOutPrepareHeader(nint handle, nint header, int size);
    [DllImport("winmm.dll")] private static extern int waveOutWrite(nint handle, nint header, int size);
    [DllImport("winmm.dll")] private static extern int waveOutUnprepareHeader(nint handle, nint header, int size);
    [DllImport("winmm.dll")] private static extern int waveOutReset(nint handle);
    [DllImport("winmm.dll")] private static extern int waveOutClose(nint handle);

    private readonly Queue<nint> _queued = new();
    private nint _handle;

    /// <summary>Returns the VB-CABLE playback device, if installed.</summary>
    public static uint? FindVirtualCable()
    {
        for (uint i = 0; i < waveOutGetNumDevs(); i++)
        {
            if (waveOutGetDevCapsW(i, out var caps, Marshal.SizeOf<Caps>()) == 0
                && caps.Name.StartsWith("CABLE Input", StringComparison.OrdinalIgnoreCase))
                return i;
        }
        return null;
    }

    private WaveOutSink(nint handle) => _handle = handle;

    /// <summary>device null means the default speakers. Returns null if it cannot be opened.</summary>
    public static WaveOutSink? Open(uint? device)
    {
        var format = new Format { Tag = 1, Channels = 1, SamplesPerSecond = 48000, BytesPerSecond = 96000, BlockAlign = 2, BitsPerSample = 16 };
        return waveOutOpen(out var handle, device ?? Mapper, ref format, 0, 0, 0) == 0 ? new WaveOutSink(handle) : null;
    }

    public void Write(byte[] pcm)
    {
        if (_handle == 0) return;
        while (_queued.TryPeek(out var first) && (Marshal.PtrToStructure<Header>(first).Flags & Done) != 0)
            Free(_queued.Dequeue());
        if (_queued.Count >= MaxQueued) return;
        if (_queued.Count == 0)
        {
            for (var i = 0; i < Cushion; i++) Enqueue(new byte[pcm.Length]);
        }
        Enqueue(pcm);
    }

    private void Enqueue(byte[] pcm)
    {
        var headerSize = Marshal.SizeOf<Header>();
        var block = Marshal.AllocHGlobal(headerSize + pcm.Length);
        Marshal.Copy(pcm, 0, block + headerSize, pcm.Length);
        Marshal.StructureToPtr(new Header { Data = block + headerSize, Length = (uint)pcm.Length }, block, false);
        if (waveOutPrepareHeader(_handle, block, headerSize) != 0)
        {
            Marshal.FreeHGlobal(block);
        }
        else if (waveOutWrite(_handle, block, headerSize) != 0)
        {
            Free(block);
        }
        else
        {
            _queued.Enqueue(block);
        }
    }

    private void Free(nint block)
    {
        waveOutUnprepareHeader(_handle, block, Marshal.SizeOf<Header>());
        Marshal.FreeHGlobal(block);
    }

    public void Dispose()
    {
        if (_handle == 0) return;
        waveOutReset(_handle);
        while (_queued.Count > 0) Free(_queued.Dequeue());
        waveOutClose(_handle);
        _handle = 0;
    }
}
