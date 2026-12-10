package sune.app.mediadown.plugin.mdi;

import sune.app.mediadown.MediaDownloader;
import sune.app.mediadown.configuration.Configuration.ConfigurationProperty;
import sune.app.mediadown.plugin.Plugin;
import sune.app.mediadown.plugin.PluginBase;
import sune.app.mediadown.plugin.PluginConfiguration;

@Plugin(
	name    = "mdi",
	title   = "plugin.mdi.title",
	version = "0.2.9-1.alpha.1",
	author  = "Sune"
)
public final class MDIPlugin extends PluginBase {
	
	private static final String PROPERTY_USE = "use";
	
	private String translatedTitle;
	private PluginConfiguration.Builder configuration;
	
	private final void initConfiguration() {
		PluginConfiguration.Builder builder
			= new PluginConfiguration.Builder(getContext().getPlugin().instance().name());
		String group = builder.name() + ".general";
		
		builder.addProperty(ConfigurationProperty.ofBoolean(PROPERTY_USE)
			.inGroup(group)
			.withDefaultValue(true));
		
		configuration = builder;
	}
	
	@Override
	public void init() throws Exception {
		translatedTitle = MediaDownloader.translation().getSingle(super.getTitle());
		initConfiguration();
		MDI.set(new MDIClient(), () -> getContext().getConfiguration().booleanValue(PROPERTY_USE));
	}
	
	@Override
	public void dispose() throws Exception {
		MDI.clear();
	}
	
	@Override
	public PluginConfiguration.Builder configuration() {
		return configuration;
	}
	
	@Override
	public String getTitle() {
		return translatedTitle;
	}
}
