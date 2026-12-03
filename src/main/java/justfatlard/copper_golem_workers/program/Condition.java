package justfatlard.copper_golem_workers.program;

/** What an {@code if} line asks of the world, there and then, without walking anywhere to ask it. */
public sealed interface Condition {

	/** A block powered, as a trigger reads it. */
	record Powered(Target at) implements Condition {
		@Override
		public String toString() {
			return "powered " + this.at;
		}
	}

	/** What the golem holds matches. {@code holding any} is holding anything at all. */
	record Holding(ItemMatch item) implements Condition {
		@Override
		public String toString() {
			return "holding " + this.item;
		}
	}

	/** A container it may open holds a matching item; for {@code nearest}, any in range does. */
	record Has(Target at, ItemMatch item) implements Condition {
		@Override
		public String toString() {
			return this.at + " has " + this.item;
		}
	}

	/** The other way round. */
	record Not(Condition inner) implements Condition {
		@Override
		public String toString() {
			return "not " + this.inner;
		}
	}
}
