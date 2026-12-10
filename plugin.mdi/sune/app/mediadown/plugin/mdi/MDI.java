package sune.app.mediadown.plugin.mdi;

import java.util.Objects;
import java.util.function.BooleanSupplier;

public final class MDI {
	
	private static volatile ContentIndex index;
	private static volatile BooleanSupplier enabled = () -> true;
	
	// Forbid anyone to create an instance of this class
	private MDI() {
	}
	
	static final void set(ContentIndex index, BooleanSupplier enabled) {
		MDI.index = Objects.requireNonNull(index);
		MDI.enabled = Objects.requireNonNull(enabled);
	}
	
	static final void clear() {
		MDI.index = null;
		MDI.enabled = () -> true;
	}
	
	public static final ContentIndex get() {
		ContentIndex current = index;
		
		if(current == null) {
			throw new IllegalStateException("MDI is not available");
		}
		
		return current;
	}
	
	public static final boolean isEnabled() {
		return index != null && enabled.getAsBoolean();
	}
}
