using System.Text.Json;

namespace Receiver.Core;

/// <summary>Strict parser for protocol v1 pointer messages. Input is untrusted.</summary>
public static class ProtocolParser
{
    public const int MaxLength = 4096;
    public const int MaxDelta = 10_000;

    public static bool TryParse(string json, out Message? message, out string? error)
    {
        message = null;
        error = null;
        if (json.Length > MaxLength) return Fail("too long", out error);

        try
        {
            using var doc = JsonDocument.Parse(json);
            var root = doc.RootElement;
            if (root.ValueKind != JsonValueKind.Object) return Fail("not an object", out error);
            if (!TryString(root, "t", out var type)) return Fail("missing type", out error);

            switch (type)
            {
                case "move":
                    if (!TryDelta(root, "dx", out var mx) || !TryDelta(root, "dy", out var my))
                        return Fail("bad move", out error);
                    message = new MoveMessage(mx, my);
                    return true;

                case "scroll":
                    if (!TryDelta(root, "dx", out var sx) || !TryDelta(root, "dy", out var sy))
                        return Fail("bad scroll", out error);
                    message = new ScrollMessage(sx, sy);
                    return true;

                case "button":
                    if (!TryString(root, "b", out var name) || !TryBool(root, "down", out var down))
                        return Fail("bad button", out error);
                    MouseButton? button = name switch
                    {
                        "left" => MouseButton.Left,
                        "right" => MouseButton.Right,
                        "middle" => MouseButton.Middle,
                        _ => null,
                    };
                    if (button is null) return Fail("unknown button", out error);
                    message = new ButtonMessage(button.Value, down);
                    return true;

                default:
                    return Fail("unsupported type", out error);
            }
        }
        catch (JsonException)
        {
            return Fail("invalid json", out error);
        }
    }

    private static bool Fail(string reason, out string? error)
    {
        error = reason;
        return false;
    }

    private static bool TryString(JsonElement o, string name, out string value)
    {
        value = "";
        if (!o.TryGetProperty(name, out var p) || p.ValueKind != JsonValueKind.String) return false;
        value = p.GetString()!;
        return true;
    }

    private static bool TryBool(JsonElement o, string name, out bool value)
    {
        value = false;
        if (!o.TryGetProperty(name, out var p) || p.ValueKind is not (JsonValueKind.True or JsonValueKind.False))
            return false;
        value = p.GetBoolean();
        return true;
    }

    private static bool TryDelta(JsonElement o, string name, out int value)
    {
        value = 0;
        return o.TryGetProperty(name, out var p) && p.ValueKind == JsonValueKind.Number
            && p.TryGetInt32(out value) && value is >= -MaxDelta and <= MaxDelta;
    }
}
