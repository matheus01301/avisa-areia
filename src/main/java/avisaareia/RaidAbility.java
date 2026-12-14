package avisaareia;

import java.util.List;
import java.util.regex.Pattern;

/** Um toque por carga, com nova tentativa quando o servidor informa espera. */
final class RaidAbility {
	private boolean spent;
	private int retryAt;
	private static final Pattern WAIT = Pattern.compile("^aguarde\\s*['\"]?(\\d+)s['\"]?\\s+para utilizar a habilidade novamente.*");
	void reset() { spent = false; retryAt = 0; }
	void onMessage(String message, int tick) {
		if (!spent) return;
		var match = WAIT.matcher(RaidMenu.text(message));
		if (match.matches()) { spent = false; retryAt = tick + Integer.parseInt(match.group(1)) * 20 + 4; }
	}
	boolean use(List<String> lines, double enemyDistance) { return use(lines, enemyDistance, 0); }
	boolean use(List<String> lines, double enemyDistance, int tick) {
		RaidSignals.Charge charge = RaidSignals.charge(lines);
		if (charge == null) return false;
		if (charge.current() < charge.capacity()) { spent = false; return false; }
		if (spent || tick < retryAt || enemyDistance > 4) return false;
		spent = true;
		return true;
	}
}
