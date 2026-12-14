package avisaareia;

import static org.junit.jupiter.api.Assertions.*;
import java.util.List;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

class SandCollectorRouteTest {
	@Test
	void detoursAroundAGapInsteadOfCrossingIt() {
		BlockPos start = new BlockPos(0, 64, 0), goal = new BlockPos(4, 64, 0);
		List<BlockPos> path = SandCollector.path(start, goal,
			p -> p.getX() >= 0 && p.getX() <= 4 && Math.abs(p.getZ()) <= 2 && !(p.getX() == 2 && p.getZ() == 0), p -> true);
		assertFalse(path.isEmpty());
		assertEquals(goal, path.getLast());
		assertTrue(path.stream().noneMatch(p -> p.getX() == 2 && p.getZ() == 0));
	}

	@Test
	void refusesAnUnreachableTarget() {
		assertTrue(SandCollector.path(new BlockPos(0, 64, 0), new BlockPos(4, 64, 0),
			p -> p.getX() >= 0 && p.getX() <= 4 && Math.abs(p.getZ()) <= 2 && p.getX() != 2, p -> true).isEmpty());
	}
}
