package justfatlard.copper_golem_workers.program;

/**
 * One thing a golem does. Each is an intent, not a motion: the golem finds its own way to where the
 * step acts, so a program survives a mob in the path or a door left open.
 */
public sealed interface Step {

	/** Take a whole stack of a matching item from a container. Needs an empty hand. */
	record Take(ItemMatch item, Target from) implements Step {
		@Override
		public String toString() {
			return "take " + this.item + " from " + this.from;
		}
	}

	/** Put what it holds into a container, if it matches. */
	record Put(ItemMatch item, Target into) implements Step {
		@Override
		public String toString() {
			return "put " + this.item + " into " + this.into;
		}
	}

	/** Press a button. */
	record Press(Target at) implements Step {
		@Override
		public String toString() {
			return "press " + this.at;
		}
	}

	/** Flip a lever. */
	record Flip(Target at) implements Step {
		@Override
		public String toString() {
			return "flip " + this.at;
		}
	}

	/** Break a block, as a copper pickaxe breaks it: at its speed, and with drops only where it is the right tool. */
	record Break(Target at) implements Step {
		@Override
		public String toString() {
			return "break " + this.at;
		}
	}

	/** Place the block it holds. */
	record Place(Target at) implements Step {
		@Override
		public String toString() {
			return "place " + this.at;
		}
	}

	/** Throw the whole stack it holds toward a block, as a player throws with the drop key. */
	record Throw(Target toward) implements Step {
		@Override
		public String toString() {
			return "throw toward " + this.toward;
		}
	}

	/** Walk to a block, to stand on a pressure plate or simply to be somewhere. */
	record Walk(Target to) implements Step {
		@Override
		public String toString() {
			return "walk to " + this.to;
		}
	}

	/** Stand still for a number of ticks. */
	record Wait(int ticks) implements Step {
		@Override
		public String toString() {
			return "wait " + this.ticks;
		}
	}

	/** File what it holds the way a sorting golem would. */
	record Sort() implements Step {
		@Override
		public String toString() {
			return "sort";
		}
	}
}
