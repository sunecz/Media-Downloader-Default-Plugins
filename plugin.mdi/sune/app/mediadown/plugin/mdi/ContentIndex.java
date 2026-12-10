package sune.app.mediadown.plugin.mdi;

import sune.app.mediadown.entity.Program;
import sune.app.mediadown.task.ListTask;

public interface ContentIndex {
	
	void programs(ListTask<Program> task, String website) throws Exception;
}
