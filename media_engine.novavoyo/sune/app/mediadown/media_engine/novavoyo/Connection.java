package sune.app.mediadown.media_engine.novavoyo;

import java.net.URI;
import java.util.Objects;

import sune.app.mediadown.media_engine.novavoyo.Authenticator.AuthenticationToken;
import sune.app.mediadown.net.Net;
import sune.app.mediadown.net.Web;
import sune.app.mediadown.util.JSON;
import sune.app.mediadown.util.JSON.JSONCollection;
import sune.app.mediadown.util.JSON.JSONObject;

public final class Connection {
	
	private static final URI URI_HTTP_BASE = Net.uri("https://http.cms.jyxo.cz/api/v1.15/");
	
	private final Context context;
	private volatile AuthenticationToken authToken;
	
	public Connection(String clientId, Device device) {
		this.context = new Context(
			Objects.requireNonNull(device),
			Objects.requireNonNull(clientId),
			Common.newUUID(),
			Common.newUUID()
		);
	}
	
	private static final Web.Request.Builder geoHint(Web.Request.Builder request) {
		return request.hint(Web.Hint.GEOLOCATION, Web.Hint.Geolocation.CZ);
	}
	
	private final JSONCollection createRequest(Request request) {
		JSONCollection data = context.json();
		data.set("context.requestId", Common.newUUID());
		
		JSONCollection payload;
		if((payload = request.payload()) != null) {
			data.set("payload", payload);
		}
		
		JSONCollection customData;
		if((customData = request.customData()) != null) {
			data.set("context.customData", JSONObject.ofString(customData.toString(true)));
		}
		
		JSONCollection playbackCapabilities;
		if((playbackCapabilities = request.playbackCapabilities()) != null) {
			data.set("playbackCapabilities", playbackCapabilities);
		}
		
		JSONCollection authorization;
		if((authorization = request.authorization()) != null) {
			data.set("authorization", authorization);
		}
		
		return data;
	}
	
	private final Response doRequest(String path, JSONCollection data) throws Exception {
		String body = data.toString(true);
		Web.Request.Builder request = geoHint(Web.Request.of(URI_HTTP_BASE.resolve(path)));
		
		AuthenticationToken authToken;
		if((authToken = this.authToken) != null) {
			request = request.header("Authorization", "Bearer " + authToken.value());
		}
		
		JSONCollection json;
		
		try(Web.Response.OfStream httpResponse = Web.requestStream(request.POST(body))) {
			if(httpResponse.statusCode() != 200) {
				throw new IllegalStateException(
					"Non-success HTTP status code: " + httpResponse.statusCode()
				);
			}
			
			json = JSON.read(httpResponse.stream());
		}
		
		String status = json.getString("result.status");
		
		switch(status) {
			case "Ok":
				return new Response(path, status, json.getCollection("data"));
			case "OkAsync":
				// From v1.9 to around v1.13 the API could serve data asynchronously, the response
				// would be then delivered through a WebSocket. The support for this has been dropped.
				throw new IllegalStateException("Unsupported asynchronous response: " + path);
			default:
				return new Response(path, status, json);
		}
	}
	
	public void authenticate(AuthenticationToken authToken) {
		this.authToken = authToken;
	}
	
	public boolean isAuthenticated() {
		return authToken != null;
	}
	
	public Response command(String path, String schema, JSONCollection args)
			throws Exception {
		JSONCollection data = args.copy();
		data.set("schema", schema);
		JSONCollection payload = JSONCollection.ofObject("command", data);
		return request(path, payload);
	}
	
	public Response request(String path) throws Exception {
		return request(path, new Request(null, null, null, null));
	}
	
	public Response request(String path, JSONCollection payload) throws Exception {
		return request(path, new Request(payload, null, null, null));
	}
	
	public Response request(String path, JSONCollection payload,
			JSONCollection customData) throws Exception {
		return request(path, new Request(payload, customData, null, null));
	}
	
	public Response request(String path, JSONCollection payload,
			JSONCollection customData, JSONCollection playbackCapabilities) throws Exception {
		return request(path, new Request(payload, customData, playbackCapabilities, null));
	}
	
	public Response request(String path, Request request) throws Exception {
		return doRequest(path, createRequest(request));
	}
	
	public static final class Request {
		
		private final JSONCollection payload;
		private final JSONCollection customData;
		private final JSONCollection playbackCapabilities;
		private final JSONCollection authorization;
		
		public Request(
			JSONCollection payload,
			JSONCollection customData,
			JSONCollection playbackCapabilities,
			JSONCollection authorization
		) {
			this.payload = payload;
			this.customData = customData;
			this.playbackCapabilities = playbackCapabilities;
			this.authorization = authorization;
		}
		
		public JSONCollection payload() {
			return payload;
		}
		
		public JSONCollection customData() {
			return customData;
		}
		
		public JSONCollection playbackCapabilities() {
			return playbackCapabilities;
		}
		
		public JSONCollection authorization() {
			return authorization;
		}
	}
	
	public static final class Response {
		
		private final String command;
		private final String status;
		private final JSONCollection data;
		
		public Response(String command, String status, JSONCollection data) {
			this.command = command;
			this.status = status;
			this.data = data;
		}
		
		public String command() {
			return command;
		}
		
		public JSONCollection data() {
			return data;
		}
		
		public boolean isSuccess() {
			return "Ok".equals(status);
		}
	}
}
