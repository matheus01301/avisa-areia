package avisaareia;

import static org.junit.jupiter.api.Assertions.*;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class DiscordProtocolTest {
	private static final long NOW = 100_000;
	private static DiscordProtocol.Request request(String action, String boot, long issued, long expires) {
		return new DiscordProtocol.Request(UUID.randomUUID().toString(), boot, action, issued, expires);
	}
	@Test void permitsOnlyTheExplicitActions() {
		for (String action : new String[] {"iniciar", "parar", "status", "rejoin", "desconectar", "retomar"}) assertNull(DiscordProtocol.validate(request(action, "boot", NOW, NOW + 10000), "boot", NOW));
		assertNotNull(DiscordProtocol.validate(request("/op jogador", "boot", NOW, NOW + 10000), "boot", NOW));
		assertNotNull(DiscordProtocol.validate(request("iniciar; spawn", "boot", NOW, NOW + 10000), "boot", NOW));
	}
	@Test void refusesOldCommandsAfterAClientRestart() {
		assertNotNull(DiscordProtocol.validate(request("iniciar", "old-boot", NOW, NOW + 10000), "new-boot", NOW));
	}
	@Test void refusesDelayedOrExcessivelyLongLivedCommands() {
		assertNotNull(DiscordProtocol.validate(request("iniciar", "boot", NOW - 20000, NOW - 10000), "boot", NOW));
		assertNotNull(DiscordProtocol.validate(request("iniciar", "boot", NOW, NOW + 16000), "boot", NOW));
		assertNotNull(DiscordProtocol.validate(request("iniciar", "boot", NOW + 6000, NOW + 10000), "boot", NOW));
	}
	@Test void refusesMissingAndNonCanonicalIds() {
		assertNotNull(DiscordProtocol.validate(null, "boot", NOW));
		assertNotNull(DiscordProtocol.validate(new DiscordProtocol.Request("../commands", "boot", "iniciar", NOW, NOW + 10000), "boot", NOW));
		assertNotNull(DiscordProtocol.validate(new DiscordProtocol.Request(null, "boot", "iniciar", NOW, NOW + 10000), "boot", NOW));
	}
}
