package sune.app.mediadown.media_engine.iprima;

import static sune.app.mediadown.media_engine.iprima.PrimaCommon.geoHint;

import java.io.IOException;
import java.net.HttpCookie;
import java.net.URI;
import java.net.http.HttpHeaders;
import java.security.InvalidKeyException;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import sune.app.mediadown.authentication.CredentialsManager;
import sune.app.mediadown.concurrent.VarLoader;
import sune.app.mediadown.media_engine.iprima.IPrimaEnginePlugin.IPrimaCredentials;
import sune.app.mediadown.media_engine.iprima.PrimaAuthenticator.Devices.Device;
import sune.app.mediadown.media_engine.iprima.PrimaAuthenticator.Profiles.Profile;
import sune.app.mediadown.media_engine.iprima.PrimaCommon.MessageException;
import sune.app.mediadown.media_engine.iprima.PrimaCommon.Nuxt;
import sune.app.mediadown.media_engine.iprima.PrimaCommon.RPC;
import sune.app.mediadown.media_engine.iprima.PrimaCommon.TranslatableException;
import sune.app.mediadown.net.Net;
import sune.app.mediadown.net.Web;
import sune.app.mediadown.net.Web.Request;
import sune.app.mediadown.net.Web.Response;
import sune.app.mediadown.util.JSON;
import sune.app.mediadown.util.JSON.JSONCollection;
import sune.app.mediadown.util.JSON.JSONObject;
import sune.app.mediadown.util.JavaScript;
import sune.app.mediadown.util.Utils;

public final class PrimaAuthenticator {
	
	private static final String URL_SESSION_CREATE;
	private static final String REFERER = "https://www.iprima.cz/";
	private static final HttpHeaders HEADERS_ANONYMOUS = Web.Headers.ofSingle("Referer", REFERER);
	
	private static final VarLoader<Session> session;
	private static final VarLoader<SessionData> sessionData;
	private static final VarLoader<HttpHeaders> sessionHeaders;
	
	static {
		URL_SESSION_CREATE = "https://ucet.iprima.cz/api/session/create";
		session = VarLoader.ofChecked(PrimaAuthenticator::initSession);
		sessionData = VarLoader.ofChecked(PrimaAuthenticator::initSessionData);
		sessionHeaders = VarLoader.ofChecked(PrimaAuthenticator::initSessionHeaders);
	}
	
	// Forbid anyone to create an instance of this class
	private PrimaAuthenticator() {
	}
	
	private static final Session login(String email, String password) throws Exception {
		String body = Net.queryString(
			"deviceName", Devices.DEFAULT_DEVICE_NAME,
			"email", email,
			"password", password
		);
		
		try(Response.OfStream response = Web.requestStream(
				geoHint(Request.of(Net.uri(URL_SESSION_CREATE))).POST(body)
		)) {
			if(response.statusCode() != 200) {
				throw new IncorrectAuthDataException();
			}
			
			return Session.parse(JSON.read(response.stream()));
		}
	}
	
	private static final Session initSession() throws Exception {
		return login(
			AuthenticationData.email(),
			AuthenticationData.password()
		);
	}
	
	private static final SessionData initSessionData() throws Exception {
		Session session = session();
		String profileId = Cached.profile().id();
		String deviceId = Cached.device().id();
		String profileTokenSecret = Profiles.profileTokenSecret();
		
		return new SessionData(
			session,
			profileId,
			deviceId,
			profileTokenSecret
		);
	}
	
	private static final HttpHeaders initSessionHeaders() throws Exception {
		Map<String, String> mutRequestHeaders = Utils.toMap("Referer", REFERER);
		Utils.merge(mutRequestHeaders, sessionData().requestHeaders());
		return Web.Headers.ofSingleMap(mutRequestHeaders);
	}
	
	private static final Session session() throws Exception {
		return session.valueChecked();
	}
	
	/** @return the session data, or {@code null} without credentials */
	public static final SessionData sessionData() throws Exception {
		return AuthenticationData.available() ? sessionData.valueChecked() : null;
	}
	
	/** @return the session headers, or only the anonymous ones without credentials */
	public static final HttpHeaders sessionHeaders() throws Exception {
		return AuthenticationData.available() ? sessionHeaders.valueChecked() : HEADERS_ANONYMOUS;
	}
	
	public static final HttpHeaders anonymousHeaders() {
		return HEADERS_ANONYMOUS;
	}
	
	/** @return a modifiable copy of the profiles, empty without credentials */
	public static final List<Profile> profiles() throws Exception {
		return AuthenticationData.available() ? new ArrayList<>(Cached.profiles()) : new ArrayList<>();
	}
	
	public static final Profile profile() throws Exception {
		return AuthenticationData.available() ? Cached.profile() : null;
	}
	
	public static final Device device() throws Exception {
		return AuthenticationData.available() ? Cached.device() : null;
	}
	
	public static final void clearSession() {
		session.unset();
		sessionData.unset();
		sessionHeaders.unset();
	}
	
	public static final class IncorrectAuthDataException extends TranslatableException {
		
		private static final long serialVersionUID = -2161157785248283759L;
		private static final String TRANSLATION_PATH = "error.incorrect_auth_data";
		
		public IncorrectAuthDataException() { super(TRANSLATION_PATH); }
		public IncorrectAuthDataException(Throwable cause) { super(TRANSLATION_PATH, cause); }
	}
	
	public static final class NoProfileFoundException extends TranslatableException {
		
		private static final long serialVersionUID = 4299510148961236319L;
		private static final String TRANSLATION_PATH = "error.no_profile_found";
		
		public NoProfileFoundException() { super(TRANSLATION_PATH); }
		public NoProfileFoundException(Throwable cause) { super(TRANSLATION_PATH, cause); }
	}
	
	private static final class Cached {
		
		private static final VarLoader<List<Profile>> profiles = VarLoader.ofChecked(Profiles::list);
		private static final VarLoader<Profile> profile = VarLoader.ofChecked(Cached::getProfile);
		private static final VarLoader<Device> device = VarLoader.ofChecked(Cached::getDevice);
		
		// Forbid anyone to create an instance of this class
		private Cached() {
		}
		
		private static final Profile getProfile() throws Exception {
			List<Profile> profiles = profiles();
			
			if(profiles.isEmpty()) {
				throw new NoProfileFoundException();
			}
			
			String profileId = AuthenticationData.profile();
			
			if(profileId == null
					|| profileId.isEmpty()
					|| profileId.equalsIgnoreCase("auto")) {
				return profiles.get(0);
			}
			
			return profiles.stream()
						.filter((p) -> p.id().equalsIgnoreCase(profileId))
						.findFirst()
						.orElseGet(() -> profiles.get(0));
		}
		
		private static final Device getDevice() throws Exception {
			Device device = Devices.getDefault();
			
			if(device == null) {
				device = Devices.createDefault();
			}
			
			return device;
		}
		
		public static final List<Profile> profiles() throws Exception {
			return profiles.valueChecked();
		}
		
		public static final Profile profile() throws Exception {
			return profile.valueChecked();
		}
		
		public static final Device device() throws Exception {
			return device.valueChecked();
		}
	}
	
	public static final class Profiles {
		
		private static final String URL_PROFILE_PAGE = "https://www.iprima.cz/profily";
		
		// Forbid anyone to create an instance of this class
		private Profiles() {
		}
		
		private static final JSONCollection findJSONCollection(
			JSONCollection collection,
			String name
		) {
			if(collection.name().equals(name)) {
				return collection;
			}
			
			return Utils.stream(collection.collectionsIterable())
						.map((c) -> findJSONCollection(c, name))
						.filter(Objects::nonNull)
						.findFirst().orElse(null);
		}
		
		public static final boolean isProfileSelectPage(URI uri) {
			return uri.toString().startsWith(URL_PROFILE_PAGE);
		}
		
		public static final List<Profile> extractProfiles(String content) throws Exception {
			Nuxt nuxt = Nuxt.extract(content);
			
			if(nuxt == null) {
				throw new IllegalStateException("Unable to Nuxt extract information");
			}
			
			List<Profile> profiles = new ArrayList<>();
			JSONCollection data = findJSONCollection(nuxt.state(), "profiles");
			
			for(JSONCollection profile : data.collectionsIterable()) {
				String id = profile.getString("ulid");
				String name = profile.getString("name");
				profiles.add(new Profile(id, name));
			}
			
			return profiles;
		}
		
		public static final List<Profile> list() throws Exception {
			Session session = session();
			Request request = geoHint(Request.of(Net.uri(URL_PROFILE_PAGE)))
				.cookies(session.cookies()) // Must include the session cookies
				.GET();
			
			return extractProfiles(Web.request(request).body());
		}
		
		public static final String profileTokenSecret() throws Exception {
			try(Response.OfString response = Web.request(
					geoHint(Request.of(Net.uri(URL_PROFILE_PAGE))).GET()
			)) {
				String body = response.body();
				int index = body.indexOf("__NUXT__.config");
				
				if(index < 0) {
					throw new IllegalStateException("Cannot obtain NUXT config");
				}
				
				JSONCollection config = JavaScript.readObject(
					Utils.bracketSubstring(body, '{', '}', false, index, body.length())
				);
				
				return config.getString("public.profileTokenSecret");
			}
		}
		
		public static final class Profile {
			
			private final String id;
			private final String name;
			
			protected Profile(String id, String name) {
				this.id = Objects.requireNonNull(id);
				this.name = Objects.requireNonNull(name);
			}
			
			public String id() { return id; }
			public String name() { return name; }
		}
	}
	
	public static final class Devices {
		
		private static final String DEFAULT_DEVICE_NAME = "Windows Chrome";
		private static final String DEFAULT_DEVICE_TYPE = "WEB";
		
		// Forbid anyone to create an instance of this class
		private Devices() {
		}
		
		private static final String accessToken() throws Exception {
			return session().accessToken();
		}
		
		private static final Device parseDevice(JSONCollection data) {
			return new Device(
				data.getString("slotId"),
				data.getString("slotType"),
				data.getString("title")
			);
		}
		
		private static final Device parseSession(JSONCollection data) {
			return new Device(
				data.getString("sessionId"),
				data.getString("deviceType"),
				data.getString("deviceName")
			);
		}
		
		private static final Stream<Device> listStream() throws Exception {
			final String method = "user.user.session.list";
			
			JSONCollection response = RPC.request(
				method,
				"_accessToken", accessToken(),
				// Looping through all devices is probably a waste of time just to find
				// our exact device since we can use any after all. Just use the default
				// pagination of 200 and be done with it.
				"pager", Map.of("offset", 0, "limit", 200)
			);
			
			if(RPC.isError(response)) {
				throw new MessageException(response.getString("error.message"));
			}
			
			return Utils.stream(response.getCollection("data.data").collectionsIterable())
						.map(Devices::parseSession);
		}
		
		public static final List<Device> list() throws Exception {
			return listStream().collect(Collectors.toList());
		}
		
		public static final Device create(String name) throws Exception {
			final String method = "user.device.slot.add";
			
			JSONCollection response = RPC.request(
				method,
				"_accessToken", accessToken(),
				"deviceSlotName", name,
				"deviceSlotType", DEFAULT_DEVICE_TYPE,
				"deviceUid", null
			);
			
			// Handle possible errors, i.e. when the device limit has been exceeded.
			if(RPC.isError(response)) {
				throw new MessageException(response.getString("error.message"));
			}
			
			return parseDevice(response.getCollection("data"));
		}
		
		public static final Device createDefault() throws Exception {
			return create(DEFAULT_DEVICE_NAME);
		}
		
		public static final boolean isValid(Device device) throws Exception {
			final String method = "user.device.slot.check";
			
			JSONCollection response = RPC.request(
				method,
				"_accessToken", accessToken(),
				"slotId", device.id()
			);
			
			if(RPC.isError(response)) {
				throw new MessageException(response.getString("error.message"));
			}
			
			return response.getBoolean("data.valid");
		}
		
		public static final Device get(String name) throws Exception {
			return listStream().filter((d) -> d.name().equals(name)).findFirst().orElse(null);
		}
		
		public static final Device getDefault() throws Exception {
			return get(DEFAULT_DEVICE_NAME);
		}
		
		public static final class Device {
			
			private final String slotId;
			private final String slotType;
			private final String slotName;
			
			protected Device(String slotId, String slotType, String slotName) {
				this.slotId = Objects.requireNonNull(slotId);
				this.slotType = Objects.requireNonNull(slotType);
				this.slotName = Objects.requireNonNull(slotName);
			}
			
			public String id() { return slotId; }
			public String type() { return slotType; }
			public String name() { return slotName; }
		}
	}
	
	private static final class Session {
		
		private final String sessionId;
		private final String ssoToken;
		private final String accessToken;
		private final String refreshToken;
		private List<HttpCookie> cookies;
		
		protected Session(
			String sessionId,
			String ssoToken,
			String accessToken,
			String refreshToken
		) {
			this.sessionId = sessionId;
			this.ssoToken = ssoToken;
			this.accessToken = accessToken;
			this.refreshToken = refreshToken;
		}
		
		public static final Session parse(JSONCollection json) {
			String sessionId = json.getString("sessionId");
			String ssoToken = Utils.base64Encode(json.toString(true));
			String accessToken = json.getString("accessToken.value");
			String refreshToken = json.getString("refreshToken.valueEncrypted");

			return new Session(
				sessionId,
				ssoToken,
				accessToken,
				refreshToken
			);
		}
		
		public List<HttpCookie> cookies() {
			if(cookies == null) {
				cookies = List.of(
					Web.Cookie.builder("prima_sso_token", ssoToken)
						.path("/")
						.maxAge(365L * 24L * 3600L) // 1 year in seconds
						.build()
				);
			}
			
			return cookies;
		}
		
		public String sessionId() { return sessionId; }
		public String accessToken() { return accessToken; }
		
		@SuppressWarnings("unused")
		public String ssoToken() { return ssoToken; }
		@SuppressWarnings("unused")
		public String refreshToken() { return refreshToken; }
	}
	
	public static final class SessionData {
		
		private final Session session;
		private final String profileId;
		private final String deviceId;
		private final String profileTokenSecret;
		private Map<String, String> requestHeaders;
		
		protected SessionData(
			Session session,
			String profileId,
			String deviceId,
			String profileTokenSecret
		) {
			this.session = session;
			this.profileId = profileId;
			this.deviceId = deviceId;
			this.profileTokenSecret = profileTokenSecret;
		}
		
		// Prima+ introduced a new required argument when obtaining media sources. This argument
		// (select token) is just a Base64-encoded information about the selected profile with
		// a session ID (usually null) and an expiration time in Unix epoch (usually 45 minutes
		// in the future). All is wrapped in a JWT token that is signed with HMAC SHA-256.
		// The signature key seems to be static and is present in the NUXT config object.
		// We can simplify the whole process to hardcode some known stuff and just find the sign
		// key just in case, when they decide to change it or if it is actually not always static.
		private final String profileSelectToken() {
			final long expSeconds = 45 * 60; // 45 minutes
			JSONCollection profileToken = JSONCollection.ofObject(
				"profileId", JSONObject.ofString(profileId),
				"sessionId", JSONObject.ofString(session.sessionId()),
				"exp", JSONObject.ofLong(System.currentTimeMillis() / 1000L + expSeconds)
			);
			
			String header = Utils.base64URLEncode("{\"alg\":\"HS256\"}");
			String body = Utils.base64URLEncode(profileToken.toString(true));
			String signature = Utils.base64URLEncodeRawAsString(
				Crypto.hmac256(header + '.' + body, profileTokenSecret)
			);
			
			return header + '.' + body + '.' + signature;
		}
		
		public final Map<String, String> requestHeaders() {
			if(requestHeaders == null) {
				requestHeaders = Utils.toMap(
					"X-OTT-Access-Token", session.accessToken(),
					"X-OTT-CDN-Url-Type", "WEB",
					"X-OTT-Device", deviceId,
					"X-OTT-User-SubProfile", profileId,
					// The new required argument must be passed in a Cookie.
					"Cookie", "prima_profile_select_token=" + profileSelectToken()
				);
			}
			
			return requestHeaders;
		}
		
		public String profileId() { return profileId; }
		public String deviceId() { return deviceId; }
		
		private static final class Crypto {
			
			private static final String HMAC_SHA256 = "HmacSHA256";
			
			private Crypto() {
			}
			
			public static final byte[] hmac256(String data, String key) {
				try {
					SecretKeySpec keySpec = new SecretKeySpec(key.getBytes(), HMAC_SHA256);
					Mac mac = Mac.getInstance(HMAC_SHA256);
					mac.init(keySpec);
					return mac.doFinal(data.getBytes());
				} catch(NoSuchAlgorithmException | InvalidKeyException ex) {
					throw new IllegalStateException("Cannot sign data", ex); // Should not happen
				}
			}
		}
	}
	
	public static final class AuthenticationData {
		
		// Forbid anyone to create an instance of this class
		private AuthenticationData() {
		}
		
		private static final IPrimaCredentials credentials() throws IOException {
			return (IPrimaCredentials) CredentialsManager.instance().get(IPrimaHelper.credentialsName());
		}
		
		/** @return the value, or {@code null} if blank or unreadable */
		private static final String value(Function<IPrimaCredentials, String> getter) {
			try {
				String value = getter.apply(credentials());
				return value == null || value.isBlank() ? null : value;
			} catch(Exception ex) {
				return null;
			}
		}
		
		public static final String email() {
			return value(IPrimaCredentials::email);
		}
		
		public static final String password() {
			return value(IPrimaCredentials::password);
		}
		
		public static final String profile() {
			return value(IPrimaCredentials::profile);
		}
		
		/** @return {@code true} if both the email and the password are set */
		public static final boolean available() {
			return email() != null && password() != null;
		}
	}
}