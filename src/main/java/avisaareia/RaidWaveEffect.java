package avisaareia;

/** Modificadores anunciados pelo servidor; sorte não é Frenesi dos inimigos. */
final class RaidWaveEffect {
	private String name = "nenhum";
	private boolean active,overlaySeen;
	private int missing;
	void reset() { name = "nenhum";active=overlaySeen=false;missing=0; }
	void message(String text) {
		String line = RaidMenu.text(text);
		if (line.startsWith("efeito:") || line.startsWith("efeito de sorte:")) {name = line;active=true;overlaySeen=false;missing=0;}
	}
	void observe(java.util.List<String> lines) {
		for(String raw:lines) {
			String line=RaidMenu.text(raw).replaceAll("[\\p{Co}]"," ");if(!line.contains("efeito atual:"))continue;
			String found=line.contains("congelamento")?"efeito: congelamento":line.contains("frenesi")&&!line.contains("tripulacao")?"efeito: frenesi":null;
			if(found==null)continue;
			name=found;overlaySeen=true;missing=0;active=!line.contains("concluido");
			var progress=java.util.regex.Pattern.compile("([0-9]+)\\s*/\\s*([0-9]+)").matcher(line);
			if(progress.find() && Integer.parseInt(progress.group(1))>=Integer.parseInt(progress.group(2)))active=false;
			return;
		}
		if(overlaySeen && ++missing>=10)active=false;
	}
	boolean frenzy() { return active && name.equals("efeito: frenesi"); }
	boolean freezing() { return active && name.equals("efeito: congelamento"); }
	String name() { return name; }
}
