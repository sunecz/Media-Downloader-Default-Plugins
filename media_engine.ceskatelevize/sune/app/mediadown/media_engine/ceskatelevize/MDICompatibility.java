package sune.app.mediadown.media_engine.ceskatelevize;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;

import sune.app.mediadown.entity.Program;
import sune.app.mediadown.task.ListTask;

final class MDICompatibility {
	
	private static final MethodHandle mh_MDI_isEnabled;
	private static final MethodHandle mh_MDI_get;
	private static final MethodHandle mh_ContentIndex_programs;
	private static final boolean available;
	
	static {
		MethodHandles.Lookup lookup = MethodHandles.lookup();
		Class<?> cls_MDI = null, cls_ContentIndex = null;
		
		try {
			cls_MDI = lookup.findClass("sune.app.mediadown.plugin.mdi.MDI");
			cls_ContentIndex = lookup.findClass("sune.app.mediadown.plugin.mdi.ContentIndex");
		} catch(ClassNotFoundException | IllegalAccessException ex) {
			// Not available, ignore
		}
		
		MethodHandle _mh_MDI_isEnabled = null;
		MethodHandle _mh_MDI_get = null;
		MethodHandle _mh_ContentIndex_programs = null;
		
		if(cls_MDI != null && cls_ContentIndex != null) {
			try {
				_mh_MDI_isEnabled = lookup.findStatic(
					cls_MDI,
					"isEnabled",
					MethodType.methodType(boolean.class)
				);
				_mh_MDI_get = lookup.findStatic(
					cls_MDI,
					"get",
					MethodType.methodType(cls_ContentIndex)
				);
				_mh_ContentIndex_programs = lookup.findVirtual(
					cls_ContentIndex,
					"programs",
					MethodType.methodType(void.class, ListTask.class, String.class)
				);
			} catch(NoSuchMethodException | IllegalAccessException ex) {
				// Not available, ignore
			}
		}
		
		mh_MDI_isEnabled = _mh_MDI_isEnabled;
		mh_MDI_get = _mh_MDI_get;
		mh_ContentIndex_programs = _mh_ContentIndex_programs;
		available = _mh_MDI_isEnabled != null
		         && _mh_MDI_get != null
		         && _mh_ContentIndex_programs != null;
	}
	
	private MDICompatibility() {}
	
	private static final void ensureAvailable() {
		if(!available) {
			throw new IllegalStateException("MDI is not available");
		}
	}
	
	public static final boolean isEnabled() {
		if(!available) return false;
		try { return (boolean) mh_MDI_isEnabled.invoke(); }
		catch(RuntimeException | Error ex) { throw ex; }
		catch(Throwable th) { throw new IllegalStateException(th); }
	}
	
	private static final Object get() {
		ensureAvailable();
		try { return mh_MDI_get.invoke(); }
		catch(RuntimeException | Error ex) { throw ex; }
		catch(Throwable th) { throw new IllegalStateException(th); }
	}
	
	public static final void programs(ListTask<Program> task, String website) throws Exception {
		Object index = get();
		try { mh_ContentIndex_programs.invoke(index, task, website); }
		catch(Exception | Error ex) { throw ex; }
		catch(Throwable th) { throw new IllegalStateException(th); }
	}
}
