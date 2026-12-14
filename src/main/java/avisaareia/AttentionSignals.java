package avisaareia;

import java.util.regex.Pattern;

/** Sinais de contato, sem afirmar que o remetente e staff autenticado. */
final class AttentionSignals {
	static boolean routineTranslation(String key) {
		return key.startsWith("death.") || java.util.Set.of("chat.type.advancement.task", "chat.type.advancement.goal", "chat.type.advancement.challenge",
			"multiplayer.player.joined", "multiplayer.player.joined.renamed", "multiplayer.player.left").contains(key);
	}
	static String reason(String message, String currentNick, boolean ownMessage, boolean systemMessage) {
		if (message == null || ownMessage) return null;
		String text = RaidMenu.text(message);
		// Relatorio estruturado do proprio Saque: o ranking sempre inclui o nick.
		if (systemMessage && routineRaidReport(message, text)) return null;
		if (currentNick != null && !currentNick.isBlank() && mentions(text, currentNick)) return "Mencao ao seu nick no chat";
		if (text.matches("^(?:\\[\\s*(?:de|from)\\b[^\\]]*\\]|mensagem privada\\b|tell de\\b|privado de\\b).*" )
			|| text.matches("^.{1,80}(?:->|➜|→)\\s*(?:voce|you)\\b.*")) return "Possivel mensagem privada";
		String author = text.split(":", 2)[0];
		boolean staff = Pattern.compile("(?:^|\\[|<)\\s*(?:staff|moderador|mod|admin|administrador|ajudante|helper)(?:[\\] >:]|$)").matcher(author).find();
		if (staff && Pattern.compile("\\b(?:responda|responde|esta ai|verificacao|pare de)\\b").matcher(text).find()) return "Possivel pedido de staff";
		return null;
	}
	private static boolean mentions(String text, String nick) {
		return Pattern.compile("(?<![a-z0-9_])" + Pattern.quote(RaidMenu.text(nick)) + "(?![a-z0-9_])").matcher(text).find();
	}
	private static boolean routineRaidReport(String raw, String text) {
		return (raw.contains("\n") || raw.contains("\\n")) && text.startsWith("relatorio do saque") && text.contains("cidade: ilha ")
			&& text.contains("ranking de abates") && text.contains("mortes totais:") && text.contains("recompensas encontradas:")
			&& text.contains("clique aqui para ver o replay");
	}
	static boolean unexpectedMove(double horizontal, double vertical, boolean expectedTransfer) {
		return !expectedTransfer && (horizontal >= 6 || Math.abs(vertical) >= 14);
	}
}
