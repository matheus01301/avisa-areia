package avisaareia;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

class RaidWaveEffectTest {
	@Test void tracksChallengeCompletionAndKeepsTheHistoricalEffectName() {var e=new RaidWaveEffect();e.message("EFEITO: FRENESI");e.observe(java.util.List.of("Efeito Atual: Frenesi 7/8 2s"));assertTrue(e.frenzy());for(int i=0;i<10;i++)e.observe(java.util.List.of("Derrote os mobs"));assertFalse(e.frenzy());assertEquals("efeito: frenesi",e.name());}
	@Test void handlesFontIconsAndFailedChallengeWithoutClearingTheDebuff() {var e=new RaidWaveEffect();e.observe(java.util.List.of("Efeito Atual: Congelamento\uE0460/8 \uE04020s"));assertTrue(e.freezing());e.observe(java.util.List.of("Efeito Atual: Congelamento Desafio falhou!"));assertTrue(e.freezing());e.observe(java.util.List.of("Efeito Atual: Congelamento 8/8 1s"));assertFalse(e.freezing());}
	@Test void harmfulFrenzyAndTheCrewsDamageBonusAreDifferent() {
		var effect = new RaidWaveEffect();
		effect.message("§c EFEITO: FRENESI"); assertTrue(effect.frenzy());
		effect.message("EFEITO DE SORTE: FRENESI DA TRIPULAÇÃO"); assertFalse(effect.frenzy());
		assertFalse(effect.freezing());
	}
	@Test void keepsTheModifierThroughOtherMessagesAndClearsItForTheNextRun() {
		var effect = new RaidWaveEffect(); effect.message(" EFEITO: CONGELAMENTO");
		assertTrue(effect.freezing()); effect.message("A lentidão aumenta com o tempo."); assertTrue(effect.freezing());
		effect.reset(); assertFalse(effect.freezing()); assertEquals("nenhum", effect.name());
	}
}
