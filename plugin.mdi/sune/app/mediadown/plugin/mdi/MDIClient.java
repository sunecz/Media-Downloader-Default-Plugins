package sune.app.mediadown.plugin.mdi;

import java.io.IOException;
import java.net.URI;
import java.util.Objects;

import sune.app.mediadown.entity.Program;
import sune.app.mediadown.net.Net;
import sune.app.mediadown.net.Web;
import sune.app.mediadown.net.Web.Request;
import sune.app.mediadown.net.Web.Response;
import sune.app.mediadown.task.ListTask;
import sune.app.mediadown.util.JSON;
import sune.app.mediadown.util.JSON.JSONCollection;
import sune.app.mediadown.util.Utils;

final class MDIClient implements ContentIndex {
	
	private static final String URL_API = "https://api.mdi.sune.app/v1";
	private static final String URL_PROGRAMS = URL_API + "/websites/%{website}s/programs?cursor=%{cursor}s&size=100";
	
	@Override
	public void programs(ListTask<Program> task, String website) throws Exception {
		Objects.requireNonNull(task);
		Objects.requireNonNull(website);
		
		String cursor = Net.encodeURL(Utils.base64URLEncode("{}"));
		
		do {
			URI reqUri = Net.uri(Utils.format(
				URL_PROGRAMS,
				"website", Net.encodeURL(website),
				"cursor", cursor
			));
			
			try(Response.OfStream response = Web.requestStream(Request.of(reqUri).GET())) {
				if(response.statusCode() != 200) {
					throw new IOException("Unable to obtain programs, status code: " + response.statusCode());
				}
				
				JSONCollection data = JSON.read(response.stream());
				JSONCollection programs = data.getCollection("programs");
				
				for(JSONCollection item : programs.collectionsIterable()) {
					URI uri = Net.uri(item.getString("uri"));
					String title = item.getString("title");
					String type = item.getString("type");
					Program program = new Program(uri, title, "type", type);
					
					if(!task.add(program)) {
						return;
					}
				}
				
				cursor = data.getString("pagination.next_cursor");
			}
		} while(cursor != null);
	}
}
