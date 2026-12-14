package avisaareia;
import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;
class RaidMobHealthTest {
	@Test void readsActualRaidHealthInsteadOfLevelNumber() {assertEquals(720,RaidMobHealth.displayed("[Nivel 1] Corsario \uE046720").orElseThrow());assertEquals(81,RaidMobHealth.displayed("Praga ❤81").orElseThrow());assertTrue(RaidMobHealth.displayed("Zombie nivel 1").isEmpty());}
	@Test void handlesFormattedHealthAndInvalidNames() {assertEquals(1250,RaidMobHealth.displayed("Boss ❤1.250").orElseThrow());assertEquals(1250,RaidMobHealth.displayed("Boss ❤1,25k").orElseThrow());assertTrue(RaidMobHealth.displayed("Boss ❤?").isEmpty());}
	@Test void prefersARealOneHitKillAcrossDifferentMobTypes() {var h=new RaidMobHealth();h.begin();assertTrue(h.hitPriority(70)<h.hitPriority(288));assertTrue(h.hitPriority(288)<h.hitPriority(720));}
	@Test void recalibratesFromHitsWithoutFollowingOneExtremeObservation() {var h=new RaidMobHealth();h.begin();for(int i=0;i<10;i++)h.learn(83);h.learn(8000);assertEquals(83,h.damagePerHit());assertEquals(8,h.hitPriority(82));assertEquals(16,h.hitPriority(84));}
}
