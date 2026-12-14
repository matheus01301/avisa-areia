package avisaareia;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Base64;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/** Balão nativo do Windows, em processo oculto, sem bloquear o cliente. */
final class WindowsNotifications {
	private static final AtomicBoolean BUSY = new AtomicBoolean();
	static void show(String title, String message) {
		show(title, message, true);
	}
	static void show(String title, String message, boolean sound) {
		if (!System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("windows") || !BUSY.compareAndSet(false, true)) return;
		Thread worker = new Thread(() -> {
			Process process = null;
			try {
				String powershell = Path.of(System.getenv("SystemRoot"), "System32", "WindowsPowerShell", "v1.0", "powershell.exe").toString();
				String encoded = Base64.getEncoder().encodeToString(script(title, message, sound).getBytes(StandardCharsets.UTF_16LE));
				process = new ProcessBuilder(powershell, "-NoLogo", "-NoProfile", "-NonInteractive", "-STA", "-WindowStyle", "Hidden", "-EncodedCommand", encoded)
					.redirectErrorStream(true).start();
				if (!process.waitFor(30, TimeUnit.SECONDS)) { process.destroy(); throw new IOException("o aviso do Windows excedeu o tempo limite"); }
				String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8).strip();
				if (process.exitValue() != 0) throw new IOException(output);
				AvisaAreia.LOGGER.info("[notificação Windows] {}", output);
			} catch (IOException | InterruptedException | RuntimeException error) {
				AvisaAreia.LOGGER.warn("Não consegui exibir o aviso do Windows: {}", error.toString());
				if (error instanceof InterruptedException) Thread.currentThread().interrupt();
			} finally {
				if (process != null && process.isAlive()) process.destroy();
				BUSY.set(false);
			}
		}, "avisa-areia-notificacao-windows");
		worker.setDaemon(true); worker.start();
	}
	static String script(String title, String message) {
		return script(title, message, true);
	}
	static String script(String title, String message, boolean sound) {
		String first = Base64.getEncoder().encodeToString(title.getBytes(StandardCharsets.UTF_8));
		String second = Base64.getEncoder().encodeToString(message.getBytes(StandardCharsets.UTF_8));
		return """
			$ErrorActionPreference = 'Stop'
			$ProgressPreference = 'SilentlyContinue'
			Add-Type -AssemblyName System.Windows.Forms
			Add-Type -AssemblyName System.Drawing
			$title = [Text.Encoding]::UTF8.GetString([Convert]::FromBase64String('%s'))
			$message = [Text.Encoding]::UTF8.GetString([Convert]::FromBase64String('%s'))
			$context = New-Object System.Windows.Forms.ApplicationContext
			$icon = New-Object System.Windows.Forms.NotifyIcon
			$timer = New-Object System.Windows.Forms.Timer
			try {
			    $icon.Icon = [System.Drawing.SystemIcons]::Exclamation
			    $icon.Text = 'Avisa Areia'
			    $icon.add_BalloonTipShown({ [Console]::WriteLine('EXIBIDA') })
			    $icon.Visible = $true
			    $timer.Interval = 15000
			    $timer.add_Tick({ $context.ExitThread() })
			    $timer.Start()
			    %s
			    $icon.ShowBalloonTip(10000, $title, $message, [System.Windows.Forms.ToolTipIcon]::Warning)
			    [System.Windows.Forms.Application]::Run($context)
			    [Console]::WriteLine('ENVIADA')
			} finally {
			    $icon.Visible = $false
			    $icon.Dispose(); $timer.Dispose(); $context.Dispose()
			}
			""".formatted(first, second, sound ? "[System.Media.SystemSounds]::Exclamation.Play()" : "");
	}
}
