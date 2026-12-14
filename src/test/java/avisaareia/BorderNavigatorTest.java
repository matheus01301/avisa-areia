package avisaareia;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

class BorderNavigatorTest {
	private final BorderNavigator.Bounds bounds = new BorderNavigator.Bounds(-1500, -1500, 1500, 1500);

	@Test
	void turnsNearEachEdgeButNotWhileTravellingAway() {
		for (double[] sample : new double[][] {{145, 1499.7, 0}, {1499.7, 145, -90}, {145, -1499.7, 180}, {-1499.7, 145, 90}}) {
			float yaw = (float) sample[2];
			assertTrue(BorderNavigator.approaching(bounds, sample[0], sample[1], yaw));
			assertFalse(BorderNavigator.approaching(bounds, sample[0], sample[1], yaw + 180));
			BorderNavigator.Plan plan = new BorderNavigator().plan(bounds, sample[0], sample[1], yaw, direction -> 0);
			assertNotNull(plan);
			double endX = sample[0] + BorderNavigator.dx(plan.heading()) * plan.laneLength();
			double endZ = sample[1] + BorderNavigator.dz(plan.heading()) * plan.laneLength();
			assertTrue(bounds.contains(endX, endZ, .6), "retorna ao interior com espaço para o corpo");
			assertFalse(BorderNavigator.approaching(bounds, endX, endZ, plan.resumeHeading()));
		}
	}

	@Test
	void cornerFallbackHeadsAwayFromBothEdges() {
		BorderNavigator.Plan plan = new BorderNavigator().plan(bounds, -1499.7, 1499.7, 45, direction -> 0);
		assertNotNull(plan);
		assertTrue(BorderNavigator.dx(plan.heading()) > 0 && BorderNavigator.dz(plan.heading()) < 0);
		assertFalse(BorderNavigator.approaching(bounds, -1499.7, 1499.7, plan.heading()));
	}

	@Test
	void readsShiftedBoundsRatherThanAssumingZeroCenter() {
		var shifted = new BorderNavigator.Bounds(125, 1460, 165, 1500);
		assertTrue(BorderNavigator.approaching(shifted, 145.33, 1499.7, 0));
		assertFalse(BorderNavigator.approaching(shifted, 145, 1480, 0));
	}

	@Test
	void successiveRowsKeepMovingSidewaysInsteadOfRetracingThePreviousRow() {
		BorderNavigator navigator = new BorderNavigator();
		var first = navigator.plan(bounds, 145, 1494, 0, direction -> 0);
		var next = navigator.plan(bounds, 138, -1494, 180, direction -> 0);
		assertNotNull(first);
		assertNotNull(next);
		assertTrue(BorderNavigator.dx(first.heading()) * BorderNavigator.dx(next.heading()) > 0);
	}

	@Test
	void doesNotChooseAnUnsafeEscape() {
		assertNull(new BorderNavigator().plan(bounds, 145, 1499, 0, direction -> Double.NEGATIVE_INFINITY));
	}
}
