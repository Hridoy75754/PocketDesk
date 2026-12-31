namespace Receiver.Desktop;

internal static class Program
{
    [STAThread]
    private static int Main(string[] args)
    {
        ApplicationConfiguration.Initialize();

        // Used by CI to render the window to a picture without opening a port.
        if (args is ["--screenshot", var path])
        {
            using var preview = new MainForm(preview: true);
            preview.SaveScreenshot(path);
            return 0;
        }

        using var mutex = new Mutex(true, "PocketDesk.Receiver", out var first);
        if (!first)
        {
            MessageBox.Show("PocketDesk আগে থেকেই চালু আছে। নিচে ঘড়ির পাশের icon দেখুন।", "PocketDesk");
            return 0;
        }
        Application.Run(new MainForm(preview: false));
        return 0;
    }
}
