package avisaareia;

import com.google.gson.Gson;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.client.multiplayer.resolver.ServerAddress;

/** Credenciais locais: nunca entram no protocolo do Discord nem no log. */
final class RejoinSettings {
	private String server, password, selector;
	String server() { return server; }
	String loginCommand() { return "login " + password; }
	String selector() { return selector; }
	static RejoinSettings load(Path file) throws IOException {
		if (Files.size(file) > 8192) throw new IOException("Configuracao local invalida");
		RejoinSettings value = new Gson().fromJson(Files.readString(file), RejoinSettings.class);
		if (value == null || value.server == null || !ServerAddress.isValidAddress(value.server)
			|| value.password == null || value.password.isBlank() || value.password.length() > 128 || value.password.matches(".*[\\s\\p{Cntrl}].*")
			|| value.selector == null || !RaidMenu.text(value.selector).equals("rankup")) throw new IOException("Configuracao local invalida");
		return value;
	}
}
