package sune.app.mediadown.media_engine.iprima;

import java.net.URI;
import java.util.Map;
import java.util.stream.Stream;

import javafx.scene.image.Image;
import sune.app.mediadown.entity.Episode;
import sune.app.mediadown.entity.MediaEngine;
import sune.app.mediadown.entity.Program;
import sune.app.mediadown.media.Media;
import sune.app.mediadown.media_engine.iprima.IPrimaHelper.ConcurrentLoop;
import sune.app.mediadown.media_engine.iprima.IPrimaHelper.DefaultMediaObtainer;
import sune.app.mediadown.media_engine.iprima.IPrimaHelper.SnippetEpisodeObtainer;
import sune.app.mediadown.media_engine.iprima.IPrimaHelper.SnippetProgramObtainer;
import sune.app.mediadown.media_engine.iprima.IPrimaHelper.StaticEpisodeObtainer;
import sune.app.mediadown.media_engine.iprima.IPrimaHelper.StaticProgramObtainer;
import sune.app.mediadown.plugin.PluginBase;
import sune.app.mediadown.plugin.PluginLoaderContext;
import sune.app.mediadown.plugin.mdi.MDI;
import sune.app.mediadown.task.ListTask;

public final class IPrimaEngine implements MediaEngine {
	
	private static final PluginBase PLUGIN = PluginLoaderContext.getContext().getInstance();
	
	public static final String TITLE   = PLUGIN.getTitle();
	public static final String VERSION = PLUGIN.getVersion();
	public static final String AUTHOR  = PLUGIN.getAuthor();
	public static final String URL     = PLUGIN.getURL();
	public static final Image  ICON    = PLUGIN.getIcon();
	
	private static final IPrima[] SUPPORTED_WEBS = {
		PrimaPlus.INSTANCE,
		ZoomIPrima.INSTANCE,
		CNNIPrima.INSTANCE,
		FreshIPrima.INSTANCE,
		ZenyIPrima.INSTANCE,
		CoolIPrima.INSTANCE,
	};
	
	// Allow to create an instance when registering the engine
	IPrimaEngine() {
	}
	
	private static final String subdomainOrNullIfIncompatible(URI uri) {
		// Check the protocol
		String protocol = uri.getScheme();
		if(!protocol.equals("http") &&
		   !protocol.equals("https"))
			return null;
		// Check the host
		String[] hostParts = uri.getHost().split("\\.", 2);
		if(hostParts.length < 2
				// Check only the second and top level domain names,
				// since there are many subdomains, and there may be
				// possibly even more in the future.
				|| !hostParts[1].equalsIgnoreCase("iprima.cz"))
			return null;
		// Otherwise, it is probably compatible URL, therefore return
		// the subdomain.
		return hostParts[0];
	}
	
	private static final IPrima sourceFromURL(URI uri, int feature) {
		String subdomain;
		if((subdomain = subdomainOrNullIfIncompatible(uri)) == null) {
			return null;
		}
		
		return Stream.of(SUPPORTED_WEBS)
					.filter((w) -> w.isCompatibleSubdomain(subdomain))
					.filter((w) -> Features.supports(w.features(), feature))
					.findFirst().orElse(null);
	}
	
	private final boolean isCompatibleSubdomain(String subdomain) {
		return subdomain != null
					&& Stream.of(SUPPORTED_WEBS)
					         .anyMatch((w) -> w.isCompatibleSubdomain(subdomain));
	}
	
	@Override
	public ListTask<Program> getPrograms() throws Exception {
		return ListTask.of((task) -> {
			// The MDI plugin is required by iPrima plugin so we can use it here directly.
			if(MDI.isEnabled()) {
				MDI.get().programs(task, "iprima");
				return; // Do not continue
			}
			
			// Note: If MDI is not enabled, PrimaPlus will call it anyway. It contains all programs
			// from all supported websites, so we do redundant work here. Keep it as-is for now.
			
			IPrima[] supportedWebs = Stream.of(SUPPORTED_WEBS)
				.filter((w) -> Features.supports(w.features(), Features.PROGRAMS))
				.toArray(IPrima[]::new);
			
			(new ConcurrentLoop<IPrima>() {
				
				@Override
				protected void iteration(IPrima web) throws Exception {
					ListTask<Program> webTask = web.getPrograms();
					webTask.forwardAdd(task);
					webTask.startAndWait();
				}
			}).iterate(supportedWebs);
		});
	}
	
	@Override
	public ListTask<Episode> getEpisodes(Program program) throws Exception {
		IPrima iprima = sourceFromURL(program.uri(), Features.EPISODES);
		
		if(iprima == null) {
			throw new IllegalStateException("Cannot obtain source from the URL");
		}
		
		return iprima.getEpisodes(program);
	}
	
	@Override
	public ListTask<Media> getMedia(URI uri, Map<String, Object> data) throws Exception {
		IPrima iprima = sourceFromURL(uri, Features.MEDIA);
		
		if(iprima == null) {
			throw new IllegalStateException("Cannot obtain source from the URL");
		}
		
		return iprima.getMedia(this, uri);
	}
	
	@Override
	public boolean isDirectMediaSupported() {
		return true;
	}
	
	@Override
	public boolean isCompatibleURI(URI uri) {
		return isCompatibleSubdomain(subdomainOrNullIfIncompatible(uri));
	}
	
	@Override
	public String title() {
		return TITLE;
	}
	
	@Override
	public String url() {
		return URL;
	}
	
	@Override
	public String version() {
		return VERSION;
	}
	
	@Override
	public String author() {
		return AUTHOR;
	}
	
	@Override
	public Image icon() {
		return ICON;
	}
	
	@Override
	public String toString() {
		return TITLE;
	}
	
	protected static final class Features {
		
		public static final int NONE = 0;
		public static final int PROGRAMS = 0b1 << 0;
		public static final int EPISODES = 0b1 << 1;
		public static final int MEDIA = 0b1 << 2;
		public static final int ALL = PROGRAMS | EPISODES | MEDIA;
		
		private Features() {
		}
		
		public static final boolean supports(int flags, int feature) {
			return (flags & feature) != 0;
		}
	}
	
	protected static interface IPrima {
		
		default ListTask<Program> getPrograms() throws Exception {
			throw new UnsupportedOperationException();
		}
		
		default ListTask<Episode> getEpisodes(Program program) throws Exception {
			throw new UnsupportedOperationException();
		}
		
		ListTask<Media> getMedia(IPrimaEngine engine, URI uri) throws Exception;
		boolean isCompatibleSubdomain(String subdomain);
		int features();
	}
	
	private static enum ZoomIPrima implements IPrima {
		INSTANCE;
		
		private static final int FEATURES = Features.ALL;
		private static final String SUBDOMAIN = "zoom";
		
		@Override
		public ListTask<Program> getPrograms() throws Exception {
			return SnippetProgramObtainer.getPrograms(SUBDOMAIN);
		}
		
		@Override
		public ListTask<Episode> getEpisodes(Program program) throws Exception {
			return StaticEpisodeObtainer.getEpisodes(program);
		}
		
		@Override
		public ListTask<Media> getMedia(IPrimaEngine engine, URI uri) throws Exception {
			return DefaultMediaObtainer.getMedia(uri, engine);
		}
		
		@Override
		public boolean isCompatibleSubdomain(String subdomain) {
			return subdomain.equalsIgnoreCase(SUBDOMAIN);
		}
		
		@Override
		public int features() {
			return FEATURES;
		}
	}
	
	private static enum CNNIPrima implements IPrima {
		INSTANCE;
		
		private static final int FEATURES = Features.ALL;
		private static final String SUBDOMAIN = "cnn";
		private static final String URL_PROGRAMS = "https://cnn.iprima.cz/porady";
		
		@Override
		public ListTask<Program> getPrograms() throws Exception {
			return StaticProgramObtainer.getPrograms(URL_PROGRAMS);
		}
		
		@Override
		public ListTask<Episode> getEpisodes(Program program) throws Exception {
			return SnippetEpisodeObtainer.getEpisodes(program);
		}
		
		@Override
		public ListTask<Media> getMedia(IPrimaEngine engine, URI uri) throws Exception {
			return DefaultMediaObtainer.getMedia(uri, engine);
		}
		
		@Override
		public boolean isCompatibleSubdomain(String subdomain) {
			return subdomain.equalsIgnoreCase(SUBDOMAIN);
		}
		
		@Override
		public int features() {
			return FEATURES;
		}
	}
	
	private static enum FreshIPrima implements IPrima {
		INSTANCE;
		
		private static final int FEATURES = Features.MEDIA;
		private static final String SUBDOMAIN = "fresh";
		
		@Override
		public ListTask<Media> getMedia(IPrimaEngine engine, URI uri) throws Exception {
			return DefaultMediaObtainer.getMedia(uri, engine);
		}
		
		@Override
		public boolean isCompatibleSubdomain(String subdomain) {
			return subdomain.equalsIgnoreCase(SUBDOMAIN);
		}
		
		@Override
		public int features() {
			return FEATURES;
		}
	}
	
	private static enum ZenyIPrima implements IPrima {
		INSTANCE;
		
		private static final int FEATURES = Features.MEDIA;
		private static final String SUBDOMAIN = "zeny";
		
		@Override
		public ListTask<Media> getMedia(IPrimaEngine engine, URI uri) throws Exception {
			return DefaultMediaObtainer.getMedia(uri, engine);
		}
		
		@Override
		public boolean isCompatibleSubdomain(String subdomain) {
			return subdomain.equalsIgnoreCase(SUBDOMAIN);
		}
		
		@Override
		public int features() {
			return FEATURES;
		}
	}
	
	private static enum CoolIPrima implements IPrima {
		INSTANCE;
		
		private static final int FEATURES = Features.MEDIA;
		private static final String SUBDOMAIN = "cool";
		
		@Override
		public ListTask<Media> getMedia(IPrimaEngine engine, URI uri) throws Exception {
			return DefaultMediaObtainer.getMedia(uri, engine);
		}
		
		@Override
		public boolean isCompatibleSubdomain(String subdomain) {
			return subdomain.equalsIgnoreCase(SUBDOMAIN);
		}
		
		@Override
		public int features() {
			return FEATURES;
		}
	}
}