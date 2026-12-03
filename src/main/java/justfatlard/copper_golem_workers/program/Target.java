package justfatlard.copper_golem_workers.program;

/**
 * Where a step acts: one exact block, written {@code 12 64 -3}, or the nearest block matching an id or
 * tag, written {@code nearest #minecraft:buttons}, found as the step starts.
 */
public sealed interface Target {

	record At(int x, int y, int z) implements Target {
		@Override
		public String toString() {
			return this.x + " " + this.y + " " + this.z;
		}
	}

	record Nearest(BlockMatch block) implements Target {
		@Override
		public String toString() {
			return "nearest " + this.block;
		}
	}
}
