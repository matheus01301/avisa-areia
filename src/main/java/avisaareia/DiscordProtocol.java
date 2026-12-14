package avisaareia;

import java.util.Set;
import java.util.UUID;

/** Comandos locais de uso único; não aceita texto livre para o chat ou console. */
final class DiscordProtocol {
	record Request(String id, String bootId, String action, long issuedAt, long expiresAt, String value) {
		Request(String id, String bootId, String action, long issuedAt, long expiresAt) { this(id, bootId, action, issuedAt, expiresAt, null); }
	}
	static String validate(Request request, String bootId, long now) {
		if (request == null || request.id() == null || request.action() == null) return "Pedido inválido.";
		try { if (!UUID.fromString(request.id()).toString().equals(request.id())) return "ID inválido."; }
		catch (IllegalArgumentException error) { return "ID inválido."; }
		if (!bootId.equals(request.bootId())) return "O Minecraft foi reiniciado; envie o comando novamente.";
		if (!Set.of("iniciar", "parar", "status", "rejoin", "desconectar", "retomar", "ilha").contains(request.action())) return "Comando não permitido.";
		if (request.action().equals("ilha")) { if (RaidIsland.parse(request.value()) == null) return "Informe o nome da ilha do menu, como Pantanal ou Kraken."; }
		else if (request.value() != null) return "Este comando nao aceita argumentos.";
		if (request.issuedAt() > now + 5000 || request.expiresAt() <= now || request.expiresAt() <= request.issuedAt()
			|| request.expiresAt() - request.issuedAt() > 15000) return "Pedido expirado; envie novamente.";
		return null;
	}
}
