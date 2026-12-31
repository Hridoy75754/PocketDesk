namespace Receiver.Core;

/// <summary>Plays microphone audio from the phone: 48 kHz, 16-bit, mono PCM.</summary>
public interface IAudioSink : IDisposable
{
    void Write(byte[] pcm);
}
