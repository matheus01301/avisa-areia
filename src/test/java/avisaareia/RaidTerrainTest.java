package avisaareia;

import static org.junit.jupiter.api.Assertions.*;
import java.util.List;
import net.minecraft.world.phys.AABB;
import org.junit.jupiter.api.Test;

class RaidTerrainTest {
	@Test void verticalTrapdoorAndFenceAreNotImaginaryFloors() {
		assertFalse(RaidNavigation.supports(List.of(new AABB(0, 0, 0, .1875, 1, 1)), 1));
		assertFalse(RaidNavigation.supports(List.of(new AABB(.8125, 0, 0, 1, 1, 1)), 1));
		assertFalse(RaidNavigation.supports(List.of(new AABB(.375, 0, .375, .625, 1.5, .625)), 1.5));
	}
	@Test void horizontalTrapdoorsSlabsAndStairsHaveRealSupport() {
		assertTrue(RaidNavigation.supports(List.of(new AABB(0, 0, 0, 1, .1875, 1)), .1875));
		assertTrue(RaidNavigation.supports(List.of(new AABB(0, 0, 0, 1, .5, 1)), .5));
		assertTrue(RaidNavigation.supports(List.of(new AABB(0, 0, 0, 1, .5, 1), new AABB(.5, .5, 0, 1, 1, 1)), 1));
	}
}
