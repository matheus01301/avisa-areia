package avisaareia;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Comparator;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.inventory.Slot;

final class RaidMenu {
	record Option(int index, int x, int y, String name, List<String> lore) {}
	static String text(String value) {
		String small = "ᴀʙᴄᴅᴇꜰɢʜɪᴊᴋʟᴍɴᴏᴘǫʀꜱᴛᴜᴠᴡxʏᴢ";
		String normal = "abcdefghijklmnopqrstuvwxyz";
		StringBuilder result = new StringBuilder();
		for (char letter : value.toLowerCase(Locale.ROOT).toCharArray()) {
			int index = small.indexOf(letter);
			result.append(index < 0 ? (letter == 'ѕ' ? 's' : letter) : normal.charAt(index));
		}
		return RaidSignals.plain(result.toString()).replaceAll("[\\p{Co}\\p{Cf}]", " ").replaceAll("\\s+", " ").trim();
	}
	static int stage(String title) {
		String clean = text(title);
		if (clean.contains("selecione uma dificuldade") || clean.contains("escolha a dificuldade")) return 3;
		if (clean.contains("selecione uma cidade") || clean.contains("escolha a ilha")) return 1;
		if (clean.contains("tripulacao") || (clean.contains("iniciar saque") && clean.contains("ilha "))) return 2;
		return clean.equals("saque") ? 0 : -1;
	}
	static boolean matches(String name, String wanted) {
		String clean = text(name);
		return clean.equals(wanted) || clean.matches(".*\\b" + java.util.regex.Pattern.quote(wanted) + "\\b.*");
	}
	static List<Slot> slots(Minecraft client, AbstractContainerScreen<?> screen) {
		return screen.getMenu().slots.stream().filter(slot -> slot.container != client.player.getInventory() && !slot.getItem().isEmpty()).toList();
	}
	static int find(Minecraft client, AbstractContainerScreen<?> screen, String wanted) {
		List<Option> options = new ArrayList<>();
		for (Slot slot : slots(client, screen)) {
			var lore = slot.getItem().get(DataComponents.LORE);
			options.add(new Option(slot.index, slot.x, slot.y, slot.getItem().getHoverName().getString(),
				lore == null ? List.of() : lore.lines().stream().map(net.minecraft.network.chat.Component::getString).toList()));
		}
		return choose(options, wanted);
	}
	static int choose(List<Option> options, String wanted) {
		List<Option> candidates = options.stream().filter(option -> matches(option.name(), wanted)).toList();
		if (candidates.isEmpty()) return -1;
		var exact = candidates.stream().filter(option -> text(option.name()).equals(wanted)).toList();
		if (!exact.isEmpty()) candidates = exact;
		if (candidates.size() == 1) return candidates.getFirst().index();
		String name = text(candidates.getFirst().name());
		List<String> lore = candidates.getFirst().lore().stream().map(RaidMenu::text).toList();
		for (Option candidate : candidates) if (!text(candidate.name()).equals(name)
			|| !candidate.lore().stream().map(RaidMenu::text).toList().equals(lore)) return -1;
		// Um ícone grande ocupa vários slots com o mesmo nome e tooltip. Só une
		// uma região contígua; botões separados ou descrições diferentes continuam ambíguos.
		var connected = new java.util.HashSet<Option>(); connected.add(candidates.getFirst());
		boolean changed;
		do {
			changed = false;
			for (Option candidate : candidates) if (!connected.contains(candidate) && connected.stream().anyMatch(other ->
				(Math.abs(candidate.x() - other.x()) == 18 && candidate.y() == other.y())
				|| (Math.abs(candidate.y() - other.y()) == 18 && candidate.x() == other.x()))) { connected.add(candidate); changed = true; }
		} while (changed);
		if (connected.size() != candidates.size()) return -1;
		double centerX = candidates.stream().mapToInt(Option::x).average().orElseThrow();
		double centerY = candidates.stream().mapToInt(Option::y).average().orElseThrow();
		return candidates.stream().min(Comparator.comparingDouble((Option option) -> Math.pow(option.x() - centerX, 2) + Math.pow(option.y() - centerY, 2))
			.thenComparingInt(Option::index)).orElseThrow().index();
	}
	static String signature(Minecraft client, AbstractContainerScreen<?> screen) {
		StringBuilder result = new StringBuilder(screen.getMenu().containerId + ":" + screen.getTitle().getString());
		for (Slot slot : slots(client, screen)) result.append('|').append(slot.index).append('=').append(slot.getItem().getHoverName().getString()).append(':').append(slot.getItem().get(DataComponents.LORE));
		return result.toString();
	}
	static RaidDifficulty difficulty(Minecraft client, AbstractContainerScreen<?> screen) {
		int index = find(client, screen, "dificuldade");
		if (index < 0) return null;
		var item = screen.getMenu().getSlot(index).getItem();
		List<String> lines = new ArrayList<>(); lines.add(item.getHoverName().getString());
		var lore = item.get(DataComponents.LORE);
		if (lore != null) for (var line : lore.lines()) lines.add(line.getString());
		return RaidDifficulty.selected(lines);
	}
	static RaidIsland selectedIsland(Minecraft client, AbstractContainerScreen<?> screen) {
		int index = find(client, screen, "iniciar");
		if (index < 0) return null;
		var lore = screen.getMenu().getSlot(index).getItem().get(DataComponents.LORE);
		if (lore == null) return null;
		for (var line : lore.lines()) {
			String clean = text(line.getString());
			if (clean.startsWith("cidade:")) return RaidIsland.parse(clean.substring(7).trim());
		}
		return null;
	}
	static void diagnose(Minecraft client, AbstractContainerScreen<?> screen) {
		AvisaAreia.LOGGER.info("[saque menu] título={}", screen.getTitle().getString());
		for (Slot slot : slots(client, screen)) AvisaAreia.LOGGER.info("[saque menu] slot={} nome={} lore={}", slot.index,
			slot.getItem().getHoverName().getString(), slot.getItem().get(DataComponents.LORE));
	}
}
