using System.Diagnostics;
using System.Drawing.Imaging;
using System.Net;
using System.Net.NetworkInformation;
using System.Net.Sockets;
using System.Security.Cryptography.X509Certificates;
using Receiver.Core;
using Receiver.Input;
using Receiver.Server;

namespace Receiver.Desktop;

internal sealed class MainForm : Form
{
    private const int Port = 47800;
    private static readonly Color Night = Color.FromArgb(7, 11, 24);
    private static readonly Color Card = Color.FromArgb(20, 28, 58);
    private static readonly Color Blue = Color.FromArgb(79, 124, 255);
    private static readonly Color Violet = Color.FromArgb(139, 92, 246);
    private static readonly Color Muted = Color.FromArgb(160, 170, 205);
    private static readonly Color Good = Color.FromArgb(53, 224, 161);

    private readonly Label _status = Caption("চালু হচ্ছে…", 11, Muted);
    private readonly Label _address = Caption("—", 24, Color.White, bold: true);
    private readonly Label _otherAddresses = Caption("", 9, Muted);
    private readonly Label _code = Caption("——", 30, Color.White, bold: true);
    private readonly Label _codeTime = Caption("", 9, Muted);
    private readonly Label _security = Caption("—", 14, Color.White, bold: true);
    private readonly Label _log = Caption("", 9, Muted);
    private readonly Button _toggle = Action("বন্ধ করুন");
    private readonly CheckBox _cable = new()
    {
        Text = "পরীক্ষা: মাইকের শব্দ speaker-এ শোনান",
        Checked = false, ForeColor = Muted, AutoSize = true,
    };
    private readonly System.Windows.Forms.Timer _clock = new() { Interval = 1000 };
    private readonly NotifyIcon _tray = new();
    private readonly bool _preview;
    // The whole layout lives here and is scaled to fill the window.
    private readonly Panel _content = new();
    private List<(Control Control, Rectangle Bounds, Font Font)>? _design;

    private Pairing? _pairing;
    private X509Certificate2? _certificate;
    private ReceiverServer? _server;
    private DateTime _codeExpires;
    private bool _exiting;

    public MainForm(bool preview)
    {
        _preview = preview;
        SuspendLayout();
        AutoScaleDimensions = new SizeF(96F, 96F);
        AutoScaleMode = AutoScaleMode.Dpi;
        Text = "PocketDesk";
        using (var stream = typeof(MainForm).Assembly.GetManifestResourceStream("app.ico")!)
            Icon = new Icon(stream);
        BackColor = Night;
        Font = new Font("Nirmala UI", 10);
        StartPosition = FormStartPosition.CenterScreen;
        ClientSize = new Size(940, 600);
        MinimumSize = new Size(700, 480);
        _content.Size = new Size(940, 600);

        var title = Caption("PocketDesk", 24, Color.White, bold: true);
        title.SetBounds(20, 14, 420, 50);
        _status.SetBounds(22, 68, 440, 26);
        _content.Controls.Add(title);
        _content.Controls.Add(_status);

        var newCode = Action("নতুন কোড");
        newCode.SetBounds(310, 52, 112, 42);
        newCode.Click += (_, _) => NewCode();
        var copy = Action("কপি");
        copy.SetBounds(330, 42, 92, 42);
        copy.Click += (_, _) => { if (_address.Text != "—") Clipboard.SetText(_address.Text); };

        AddCard("১. PC-র IP ঠিকানা (ফোনে এটা লিখুন)", new Rectangle(20, 108, 440, 150), Blue,
            (_address, new Rectangle(14, 36, 310, 60)), (copy, copy.Bounds),
            (_otherAddresses, new Rectangle(16, 106, 410, 36)));
        AddCard("২. Pairing Code (ফোনে এটা দিন)", new Rectangle(20, 270, 440, 150), Violet,
            (_code, new Rectangle(14, 36, 290, 66)), (newCode, newCode.Bounds),
            (_codeTime, new Rectangle(16, 112, 410, 26)));
        AddCard("৩. Security ID (ফোনের সাথে মিলিয়ে দেখুন)", new Rectangle(20, 432, 440, 100), Good,
            (_security, new Rectangle(14, 42, 415, 40)));

        var steps = Caption(
            "১. ফোন ও PC একই Wi-Fi-তে রাখুন\n২. ফোনে PocketDesk খুলুন\n৩. IP লিখে \"কানেক্ট\" চাপুন\n৪. Security ID মিলিয়ে Code দিন",
            11, Color.White);
        steps.SetBounds(14, 42, 415, 130);
        AddCard("কিভাবে কানেক্ট করবেন", new Rectangle(480, 108, 440, 190), Blue, (steps, steps.Bounds));

        _cable.Location = new Point(482, 316);
        _content.Controls.Add(_cable);
        var help = Caption("Window বন্ধ করলেও অ্যাপটি ঘড়ির পাশে চালু থাকবে।", 10, Muted);
        help.SetBounds(480, 352, 440, 28);
        _content.Controls.Add(help);

        _toggle.SetBounds(480, 396, 214, 50);
        _toggle.Click += async (_, _) =>
        {
            if (_server is null) await StartAsync();
            else await StopAsync();
        };
        var forget = Action("সব ফোন মুছুন");
        forget.SetBounds(706, 396, 214, 50);
        forget.Click += async (_, _) => await ForgetAsync();
        _content.Controls.Add(_toggle);
        _content.Controls.Add(forget);
        _log.SetBounds(480, 458, 440, 74);
        _content.Controls.Add(_log);
        Controls.Add(_content);
        ResumeLayout(false);
        PerformLayout();

        _clock.Tick += (_, _) => ShowCodeTime();
        if (!preview) SetUpTray();
    }

    protected override void OnLoad(EventArgs e)
    {
        base.OnLoad(e);
        _design = Descendants(_content).Prepend(_content).Select(c => (c, c.Bounds, c.Font)).ToList();
        if (!_preview) WindowState = FormWindowState.Maximized;
        Fit();
    }

    protected override void OnResize(EventArgs e)
    {
        base.OnResize(e);
        Fit();
    }

    private void Fit()
    {
        if (_design is null || WindowState == FormWindowState.Minimized) return;
        var design = _design[0].Bounds.Size;
        var factor = Math.Min((float)ClientSize.Width / design.Width, (float)ClientSize.Height / design.Height);
        if (factor <= 0) return;
        SuspendLayout();
        foreach (var (control, bounds, font) in _design)
        {
            control.Font = new Font(font.FontFamily, font.Size * factor, font.Style);
            control.Bounds = new Rectangle((int)(bounds.X * factor), (int)(bounds.Y * factor),
                (int)(bounds.Width * factor), (int)(bounds.Height * factor));
        }
        _content.Location = new Point((ClientSize.Width - _content.Width) / 2, (ClientSize.Height - _content.Height) / 2);
        ResumeLayout();
    }

    private static IEnumerable<Control> Descendants(Control parent) =>
        parent.Controls.Cast<Control>().SelectMany(c => Descendants(c).Prepend(c));

    public void SaveScreenshot(string path)
    {
        _status.Text = "● চালু, ফোনের অপেক্ষায়";
        _status.ForeColor = Good;
        _address.Text = "192.168.0.105";
        _otherAddresses.Text = "Wi-Fi";
        _code.Text = "482 913";
        _codeTime.Text = "মেয়াদ বাকি 1:58";
        _security.Text = "1A2B 3C4D 5E6F 7A8B";
        Show();
        Application.DoEvents();
        using var bitmap = new Bitmap(Width, Height);
        DrawToBitmap(bitmap, new Rectangle(Point.Empty, Size));
        bitmap.Save(path, ImageFormat.Png);
    }

    protected override async void OnShown(EventArgs e)
    {
        base.OnShown(e);
        if (!_preview) await StartAsync();
    }

    protected override void OnFormClosing(FormClosingEventArgs e)
    {
        // The close button only hides the window; "Exit" in the tray quits.
        if (!_preview && !_exiting && e.CloseReason == CloseReason.UserClosing)
        {
            e.Cancel = true;
            Hide();
            _tray.ShowBalloonTip(2000, "PocketDesk", "PocketDesk চালু আছে।", ToolTipIcon.Info);
        }
        base.OnFormClosing(e);
    }

    protected override void Dispose(bool disposing)
    {
        if (disposing)
        {
            _tray.Dispose();
            _clock.Dispose();
            _certificate?.Dispose();
        }
        base.Dispose(disposing);
    }

    private void SetUpTray()
    {
        var menu = new ContextMenuStrip();
        menu.Items.Add("খুলুন", null, (_, _) => Restore());
        menu.Items.Add("Exit", null, async (_, _) =>
        {
            _exiting = true;
            await StopAsync();
            Close();
        });
        _tray.Icon = Icon;
        _tray.Text = "PocketDesk";
        _tray.ContextMenuStrip = menu;
        _tray.DoubleClick += (_, _) => Restore();
        _tray.Visible = true;
    }

    private void Restore()
    {
        Show();
        WindowState = FormWindowState.Maximized;
        Activate();
    }

    private async Task StartAsync()
    {
        _toggle.Enabled = false;
        try
        {
            var folder = Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData), "PocketDesk");
            _certificate ??= Certificates.LoadOrCreate(folder);
            _pairing ??= new Pairing(folder);
            var mouse = new SendInputMouse();
            var keyboard = new SendInputKeyboard();
            var server = new ReceiverServer(_pairing, _certificate,
                () => new InputSession(mouse, keyboard), Log, OpenSpeaker);
            await server.StartAsync(Port);
            _server = server;
            _security.Text = Certificates.ShortFingerprint(_certificate);
            ShowAddresses();
            NewCode();
            _clock.Start();
            _status.Text = "● চালু, ফোনের অপেক্ষায়";
            _status.ForeColor = Good;
            _toggle.Text = "বন্ধ করুন";
        }
        catch (Exception e)
        {
            _status.Text = "● চালু করা যায়নি";
            _status.ForeColor = Color.Salmon;
            _toggle.Text = "চালু করুন";
            _log.Text = e.Message;
        }
        finally
        {
            _toggle.Enabled = true;
        }
    }

    private async Task StopAsync()
    {
        if (_server is not { } server) return;
        _server = null;
        _toggle.Enabled = false;
        _clock.Stop();
        try { await server.StopAsync(); }
        catch (OperationCanceledException) { }
        _status.Text = "● বন্ধ";
        _status.ForeColor = Muted;
        _code.Text = "——";
        _codeTime.Text = "";
        _toggle.Text = "চালু করুন";
        _toggle.Enabled = true;
    }

    private async Task ForgetAsync()
    {
        if (_pairing is null) return;
        var answer = MessageBox.Show(this, "সব paired ফোন মুছবেন? আবার pair করতে হবে।", "PocketDesk",
            MessageBoxButtons.YesNo, MessageBoxIcon.Question);
        if (answer != DialogResult.Yes) return;
        _pairing.RevokeAll();
        // Restarting drops phones that are connected right now.
        await StopAsync();
        await StartAsync();
    }

    private void NewCode()
    {
        if (_server is null || _pairing is null) return;
        _code.Text = _pairing.NewCode().Insert(3, " ");
        _codeExpires = DateTime.UtcNow + Pairing.CodeLifetime;
        ShowCodeTime();
    }

    private void ShowCodeTime()
    {
        var left = _codeExpires - DateTime.UtcNow;
        _codeTime.Text = left > TimeSpan.Zero
            ? $"মেয়াদ বাকি {left:m\\:ss}। একবার ব্যবহার করা যাবে।"
            : "মেয়াদ শেষ। \"নতুন কোড\" চাপুন।";
    }

    private void ShowAddresses()
    {
        // Adapters with a gateway are the real Wi-Fi or LAN, so they come first.
        var found = NetworkInterface.GetAllNetworkInterfaces()
            .Where(n => n.OperationalStatus == OperationalStatus.Up && n.NetworkInterfaceType != NetworkInterfaceType.Loopback)
            .OrderByDescending(n => n.GetIPProperties().GatewayAddresses.Count > 0)
            .SelectMany(n => n.GetIPProperties().UnicastAddresses
                .Where(a => a.Address.AddressFamily == AddressFamily.InterNetwork && !IPAddress.IsLoopback(a.Address))
                .Select(a => (Ip: a.Address.ToString(), n.Name)))
            .ToList();
        _address.Text = found.Count > 0 ? found[0].Ip : "—";
        _otherAddresses.Text = found.Count == 0 ? "Network পাওয়া যায়নি। Wi-Fi দেখুন।"
            : found[0].Name + (found.Count > 1 ? "  |  অন্য: " + string.Join(", ", found.Skip(1).Take(2).Select(f => f.Ip)) : "");
    }

    /// <summary>
    /// The phone voice goes only into VB-CABLE. Playing it on the speakers would
    /// be heard as a double voice, so that happens only when the test box is ticked.
    /// </summary>
    private IAudioSink OpenSpeaker()
    {
        if (_cable.Checked)
        {
            Log("পরীক্ষা চলছে: মাইক speaker-এ বাজছে।");
            return (IAudioSink?)WaveOutSink.Open(null) ?? new SilentSink();
        }
        if (WaveOutSink.FindVirtualCable() is { } device && WaveOutSink.Open(device) is { } sink)
        {
            Log("মাইক চালু। Zoom বা অন্য অ্যাপে 'CABLE Output' বেছে নিন।");
            return sink;
        }
        Log("VB-CABLE পাওয়া যায়নি, তাই মাইক কাজ করবে না।");
        OfferCable();
        return new SilentSink();
    }

    private void OfferCable()
    {
        if (IsDisposed || !IsHandleCreated) return;
        BeginInvoke(() =>
        {
            Restore();
            var answer = MessageBox.Show(this,
                "ফোনকে মাইক্রোফোন বানাতে VB-CABLE লাগবে।\nDownload page খুলবেন? Install করে PC restart দিন।",
                "PocketDesk", MessageBoxButtons.YesNo, MessageBoxIcon.Information);
            if (answer == DialogResult.Yes)
                Process.Start(new ProcessStartInfo("https://vb-audio.com/Cable/") { UseShellExecute = true });
        });
    }

    private sealed class SilentSink : IAudioSink
    {
        public void Write(byte[] pcm) { }
        public void Dispose() { }
    }

    private void Log(string message)
    {
        if (IsDisposed || !IsHandleCreated) return;
        BeginInvoke(() => _log.Text = message);
    }

    private void AddCard(string title, Rectangle area, Color accent, params (Control Control, Rectangle Bounds)[] items)
    {
        var card = new Panel { BackColor = Card, Bounds = area };
        var stripe = new Panel { BackColor = accent };
        stripe.SetBounds(0, 0, 6, area.Height);
        var heading = Caption(title, 11, accent, bold: true);
        heading.SetBounds(14, 8, area.Width - 24, 28);
        card.Controls.Add(stripe);
        card.Controls.Add(heading);
        foreach (var (control, bounds) in items)
        {
            control.Bounds = bounds;
            card.Controls.Add(control);
        }
        _content.Controls.Add(card);
    }

    private static Label Caption(string text, float size, Color color, bool bold = false) => new()
    {
        Text = text,
        ForeColor = color,
        BackColor = Color.Transparent,
        Font = new Font("Nirmala UI", size, bold ? FontStyle.Bold : FontStyle.Regular),
    };

    private static Button Action(string text)
    {
        var button = new Button
        {
            Text = text,
            FlatStyle = FlatStyle.Flat,
            BackColor = Color.FromArgb(48, 40, 104),
            ForeColor = Color.White,
            Cursor = Cursors.Hand,
        };
        button.FlatAppearance.BorderColor = Violet;
        return button;
    }
}
