package sune.app.mediadown.plugin.mdi;

import sune.app.mediadown.MediaDownloader;
import sune.app.mediadown.plugin.Plugin;
import sune.app.mediadown.plugin.PluginBase;

@Plugin(
	name    = "mdi",
	title   = "plugin.mdi.title",
	version = "0.2.9-1.alpha.1",
	author  = "Sune"
)
public final class MDIPlugin extends PluginBase {
	
	private String translatedTitle;
	
	@Override
	public void init() throws Exception {
		translatedTitle = MediaDownloader.translation().getSingle(super.getTitle());
	}
	
	@Override
	public void dispose() throws Exception {
		// Do nothing
	}
	
	@Override
	public String getTitle() {
		return translatedTitle;
	}
}
