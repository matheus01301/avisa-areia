package avisaareia;

/** Nome da opcao do menu, nunca texto livre para comandos do servidor. */
record RaidIsland(String id, String label) {
	static final RaidIsland KRAKEN = new RaidIsland("ilha kraken", "Ilha Kraken");
	static final RaidIsland PANTANAL = new RaidIsland("ilha pantanal", "Ilha Pantanal");
	static RaidIsland parse(String value) {
		if (value == null || value.length() > 64 || value.chars().anyMatch(Character::isISOControl)) return null;
		String clean = RaidMenu.text(value);
		if (!clean.matches("[\\p{L}\\p{N}][\\p{L}\\p{N} .'-]{0,47}")) return null;
		String name = clean.startsWith("ilha ") ? clean : "ilha " + clean;
		if (name.equals(KRAKEN.id)) return KRAKEN;
		if (name.equals(PANTANAL.id)) return PANTANAL;
		if (name.equals("ilha") || name.equals("ilha ilha")) return null;
		return new RaidIsland(name, "Ilha " + name.substring(5));
	}
	boolean matches(String text) { return RaidMenu.text(text).equals(id); }
	boolean pantanal() { return id.equals(PANTANAL.id); }
}
