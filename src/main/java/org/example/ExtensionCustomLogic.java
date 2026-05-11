package org.example;

import com.nandbox.bots.api.Nandbox;
import com.nandbox.bots.api.NandboxClient;
import com.nandbox.bots.api.data.*;
import com.nandbox.bots.api.inmessages.*;
import com.nandbox.bots.api.outmessages.*;
import com.nandbox.bots.api.util.*;
import com.nandbox.bots.api.test.*;

import net.minidev.json.*;
import net.minidev.json.parser.JSONParser;

import org.example.CallbackAdapter;
import java.io.FileInputStream;
import java.io.IOException;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.Properties;

public class ExtensionCustomLogic extends CallbackAdapter {
    private Nandbox.Api api;

    private static final String DEFAULT_UNITS = "metric";
    private static final int HTTP_TIMEOUT_MS = 12000;

    private final String openWeatherApiKey;
    private final String openWeatherBaseUrl;

    public ExtensionCustomLogic() {
        Properties p = new Properties();
        String key = null;
        String base = null;
        FileInputStream in = null;
        try {
            in = new FileInputStream("openweather.properties");
            p.load(in);
            key = trimToNull(p.getProperty("OpenWeatherApiKey"));
            base = trimToNull(p.getProperty("OpenWeatherBaseUrl"));
        } catch (Exception ignore) {
        } finally {
            if (in != null) {
                try { in.close(); } catch (Exception ignore2) {}
            }
        }

        if (base == null) {
            base = "https://api.openweathermap.org";
        }

        String envKey = trimToNull(System.getenv("OPENWEATHER_API_KEY"));
        if (key == null && envKey != null) {
            key = envKey;
        }

        if (key == null) {
            key = "12345678901234567890";
        }

        this.openWeatherApiKey = key;
        this.openWeatherBaseUrl = base;
    }

    public static void main(String[] args) throws Exception {
        String TOKEN = "";
	Properties properties = new Properties();
        FileInputStream input = null;
        try {
            input = new FileInputStream("token.properties");
            properties.load(input);
            TOKEN = properties.getProperty("Token");
            System.out.println("Token: " + TOKEN);
        } catch (IOException e) {
            e.printStackTrace();
        } finally {
            if (input != null) {
                try { input.close(); } catch (Exception ignore) {}
            }
        }
        NandboxClient client = NandboxClient.get();
        client.connect(TOKEN, new ExtensionCustomLogic());
    }

    @Override
    public void onConnect(Nandbox.Api api) {
        this.api = api;
    }

    @Override
    public void onReceive(IncomingMessage incomingMsg) {
        if (incomingMsg == null || api == null) {
            return;
        }

        String chatId = incomingMsg.getChat() != null ? incomingMsg.getChat().getId() : null;
        String text = incomingMsg.getText();
        String reference = Utils.getUniqueId();
        String userId = incomingMsg.getFrom() != null ? incomingMsg.getFrom().getId() : null;
        String appId = incomingMsg.getAppId();
        Integer chatSettings = incomingMsg.getChatSettings();

        if (chatId == null || userId == null || appId == null) {
            return;
        }

        String cleaned = text == null ? "" : text.trim();
        if (cleaned.length() == 0) {
            sendTextSafe(chatId, "Send /weather <city>\nExample: /weather London\nOr: /weather 30.0444,31.2357", reference, userId, chatSettings, appId);
            return;
        }

        if (equalsAnyIgnoreCase(cleaned, "/start", "start")) {
            sendTextSafe(chatId, "Tes\n\nCommands:\n/weather <city>\n/weather <lat>,<lon>\n/help", reference, userId, chatSettings, appId);
            return;
        }

        if (equalsAnyIgnoreCase(cleaned, "/help", "help") || cleaned.equals("?")) {
            sendTextSafe(chatId, "Commands:\n/weather <city>\n/weather <lat>,<lon>\n\nExamples:\n/weather Paris\n/weather 40.7128,-74.0060", reference, userId, chatSettings, appId);
            return;
        }

        if (startsWithIgnoreCase(cleaned, "/weather") || startsWithIgnoreCase(cleaned, "weather")) {
            String argsPart;
            int sp = cleaned.indexOf(' ');
            if (sp >= 0) {
                argsPart = cleaned.substring(sp + 1).trim();
            } else {
                argsPart = "";
            }

            if (argsPart.length() == 0) {
                sendTextSafe(chatId, "Usage: /weather <city> OR /weather <lat>,<lon>\nExample: /weather London", reference, userId, chatSettings, appId);
                return;
            }

            try {
                WeatherResult r = fetchWeather(argsPart);
                String reply = formatWeather(r);
                api.sendText(chatId, reply, Utils.getUniqueId(), null, userId, 0, false, chatSettings, null, null, null, appId);
            } catch (Exception ex) {
                String msg = "Couldn't get weather right now.";
                String det = trimToNull(ex.getMessage());
                if (det != null) {
                    msg += "\nDetails: " + det;
                }
                api.sendText(chatId, msg, Utils.getUniqueId(), null, userId, 0, false, chatSettings, null, null, null, appId);
            }
            return;
        }

        sendTextSafe(chatId, "Unknown command. Type /help", reference, userId, chatSettings, appId);
    }

    @Override
    public void onReceive(JSONObject obj) {
        if (obj == null) {
            return;
        }
        Object type = obj.get("type");
        if (type != null) {
            String t = String.valueOf(type);
            if ("message".equalsIgnoreCase(t) || "incomingMessage".equalsIgnoreCase(t) || "chat.message".equalsIgnoreCase(t)) {
                return;
            }
        }
        Object message = obj.get("message");
        if (message != null) {
            return;
        }
    }

    @Override
    public void onClose() {}

    @Override
    public void onError() {}

    @Override
    public void onChatMenuCallBack(ChatMenuCallback chatMenuCallback) {}

    @Override
    public void onInlineMessageCallback(InlineMessageCallback inlineMsgCallback) {}

    @Override
    public void onMessagAckCallback(MessageAck msgAck) {}

    @Override
    public void onUserJoinedBot(User user) {}

    @Override
    public void onChatMember(ChatMember chatMember) {}

    @Override
    public void onChatAdministrators(ChatAdministrators chatAdministrators) {}

    @Override
    public void userStartedBot(User user) {}

    @Override
    public void onMyProfile(User user) {}

    @Override
    public void onProductDetail(ProductItemResponse productItem) {}

    @Override
    public void onCollectionProduct(GetProductCollectionResponse collectionProduct) {}

    @Override
    public void listCollectionItemResponse(ListCollectionItemResponse collections) {}

    @Override
    public void onUserDetails(User user, String appId) {}

    @Override
    public void userStoppedBot(User user) {}

    @Override
    public void userLeftBot(User user) {}

    @Override
    public void permanentUrl(PermanentUrl permenantUrl) {}

    @Override
    public void onChatDetails(Chat chat, String appId) {}

    @Override
    public void onInlineSearh(InlineSearch inlineSearch) {}

    @Override
    public void onBlackListPattern(Pattern pattern) {}

    @Override
    public void onWhiteListPattern(Pattern pattern) {}

    @Override
    public void onBlackList(BlackList blackList) {}

    @Override
    public void onDeleteBlackList(List_ak blackList) {}

    @Override
    public void onWhiteList(WhiteList whiteList) {}

    @Override
    public void onDeleteWhiteList(List_ak whiteList) {}

    @Override
    public void onScheduleMessage(IncomingMessage incomingScheduleMsg) {}

    @Override
    public void onWorkflowDetails(WorkflowDetails workflowDetails) {}

    @Override
    public void onCreateChat(Chat chat) {}

    @Override
    public void onMenuCallBack(MenuCallback menuCallback) {}

    private void sendTextSafe(String chatId, String msg, String reference, String userId, Integer chatSettings, String appId) {
        if (api == null) {
            return;
        }
        api.sendText(chatId, msg, reference != null ? reference : Utils.getUniqueId(), null, userId, 0, false, chatSettings, null, null, null, appId);
    }

    private WeatherResult fetchWeather(String query) throws Exception {
        if (trimToNull(openWeatherApiKey) == null) {
            throw new Exception("Missing OpenWeather API key");
        }

        String q = query.trim();
        String url;

        LatLon ll = parseLatLon(q);
        if (ll != null) {
            url = openWeatherBaseUrl + "/data/2.5/weather?lat=" + URLEncoder.encode(ll.lat, "UTF-8") + "&lon=" + URLEncoder.encode(ll.lon, "UTF-8") + "&appid=" + URLEncoder.encode(openWeatherApiKey, "UTF-8") + "&units=" + URLEncoder.encode(DEFAULT_UNITS, "UTF-8");
        } else {
            url = openWeatherBaseUrl + "/data/2.5/weather?q=" + URLEncoder.encode(q, "UTF-8") + "&appid=" + URLEncoder.encode(openWeatherApiKey, "UTF-8") + "&units=" + URLEncoder.encode(DEFAULT_UNITS, "UTF-8");
        }

        HttpURLConnection con = null;
        InputStream is = null;
        int code = -1;
        String body;
        try {
            URL u = new URL(url);
            con = (HttpURLConnection) u.openConnection();
            con.setRequestMethod("GET");
            con.setConnectTimeout(HTTP_TIMEOUT_MS);
            con.setReadTimeout(HTTP_TIMEOUT_MS);
            con.setUseCaches(false);
            con.setRequestProperty("Accept", "application/json");

            code = con.getResponseCode();
            if (code >= 200 && code < 300) {
                is = con.getInputStream();
            } else {
                is = con.getErrorStream();
            }

            body = readAll(is);
        } finally {
            if (is != null) {
                try { is.close(); } catch (Exception ignore) {}
            }
            if (con != null) {
                try { con.disconnect(); } catch (Exception ignore) {}
            }
        }

        if (code < 200 || code >= 300) {
            String msg = "OpenWeather error (HTTP " + code + ")";
            String owMsg = extractOpenWeatherMessage(body);
            if (owMsg != null) {
                msg += ": " + owMsg;
            }
            throw new Exception(msg);
        }

        JSONParser parser = new JSONParser(JSONParser.MODE_PERMISSIVE);
        Object parsed;
        try {
            parsed = parser.parse(body);
        } catch (Exception e) {
            throw new Exception("Invalid weather response");
        }

        if (!(parsed instanceof JSONObject)) {
            throw new Exception("Unexpected weather response");
        }

        JSONObject obj = (JSONObject) parsed;
        WeatherResult r = new WeatherResult();

        JSONObject main = obj.get("main") instanceof JSONObject ? (JSONObject) obj.get("main") : null;
        if (main != null) {
            r.temp = toDouble(main.get("temp"));
            r.feelsLike = toDouble(main.get("feels_like"));
            r.humidity = toLong(main.get("humidity"));
            r.pressure = toLong(main.get("pressure"));
        }

        JSONObject wind = obj.get("wind") instanceof JSONObject ? (JSONObject) obj.get("wind") : null;
        if (wind != null) {
            r.windSpeed = toDouble(wind.get("speed"));
        }

        JSONArray weatherArr = obj.get("weather") instanceof JSONArray ? (JSONArray) obj.get("weather") : null;
        if (weatherArr != null && weatherArr.size() > 0 && weatherArr.get(0) instanceof JSONObject) {
            JSONObject w0 = (JSONObject) weatherArr.get(0);
            r.weatherMain = toStringSafe(w0.get("main"));
            r.weatherDesc = toStringSafe(w0.get("description"));
        }

        r.city = toStringSafe(obj.get("name"));
        JSONObject sys = obj.get("sys") instanceof JSONObject ? (JSONObject) obj.get("sys") : null;
        if (sys != null) {
            r.country = toStringSafe(sys.get("country"));
        }

        JSONObject coord = obj.get("coord") instanceof JSONObject ? (JSONObject) obj.get("coord") : null;
        if (coord != null) {
            r.lat = toDouble(coord.get("lat"));
            r.lon = toDouble(coord.get("lon"));
        }

        if (trimToNull(r.city) == null && ll != null) {
            r.city = ll.lat + "," + ll.lon;
        }

        return r;
    }

    private String formatWeather(WeatherResult r) {
        String place = safe(r.city);
        if (trimToNull(r.country) != null) {
            place = place + ", " + r.country;
        }

        String desc = trimToNull(r.weatherDesc);
        if (desc == null) {
            desc = trimToNull(r.weatherMain);
        }
        if (desc == null) {
            desc = "N/A";
        }

        String t = r.temp != null ? round1(r.temp) + " C" : "N/A";
        String f = r.feelsLike != null ? round1(r.feelsLike) + " C" : "N/A";
        String h = r.humidity != null ? String.valueOf(r.humidity) + "%" : "N/A";
        String w = r.windSpeed != null ? round1(r.windSpeed) + " m/s" : "N/A";
        String p = r.pressure != null ? String.valueOf(r.pressure) + " hPa" : "N/A";

        String loc = "";
        if (r.lat != null && r.lon != null) {
            loc = "\nLocation: " + round4(r.lat) + "," + round4(r.lon);
        }

        return "Weather for " + place + "\n" +
                "Condition: " + capitalize(desc) + "\n" +
                "Temp: " + t + " (Feels: " + f + ")\n" +
                "Humidity: " + h + "\n" +
                "Wind: " + w + "\n" +
                "Pressure: " + p +
                loc;
    }

    private static String extractOpenWeatherMessage(String body) {
        if (body == null) {
            return null;
        }
        try {
            JSONParser p = new JSONParser(JSONParser.MODE_PERMISSIVE);
            Object o = p.parse(body);
            if (o instanceof JSONObject) {
                Object m = ((JSONObject) o).get("message");
                if (m != null) {
                    String s = String.valueOf(m).trim();
                    return s.length() > 0 ? s : null;
                }
            }
        } catch (Exception ignore) {
        }
        return null;
    }

    private static String readAll(InputStream is) throws Exception {
        if (is == null) {
            return "";
        }
        BufferedReader br = new BufferedReader(new InputStreamReader(is, "UTF-8"));
        StringBuffer sb = new StringBuffer();
        char[] buf = new char[4096];
        int n;
        while ((n = br.read(buf)) != -1) {
            sb.append(buf, 0, n);
        }
        return sb.toString();
    }

    private static boolean startsWithIgnoreCase(String s, String prefix) {
        if (s == null || prefix == null) {
            return false;
        }
        if (s.length() < prefix.length()) {
            return false;
        }
        return s.substring(0, prefix.length()).toLowerCase().equals(prefix.toLowerCase());
    }

    private static boolean equalsAnyIgnoreCase(String s, String a, String b) {
        if (s == null) {
            return false;
        }
        return s.equalsIgnoreCase(a) || s.equalsIgnoreCase(b);
    }

    private static String trimToNull(String s) {
        if (s == null) {
            return null;
        }
        String t = s.trim();
        return t.length() == 0 ? null : t;
    }

    private static String toStringSafe(Object o) {
        if (o == null) {
            return null;
        }
        String s = String.valueOf(o);
        return trimToNull(s);
    }

    private static Double toDouble(Object o) {
        if (o == null) {
            return null;
        }
        if (o instanceof Number) {
            return new Double(((Number) o).doubleValue());
        }
        try {
            return new Double(Double.parseDouble(String.valueOf(o)));
        } catch (Exception e) {
            return null;
        }
    }

    private static Long toLong(Object o) {
        if (o == null) {
            return null;
        }
        if (o instanceof Number) {
            return new Long(((Number) o).longValue());
        }
        try {
            return new Long(Long.parseLong(String.valueOf(o)));
        } catch (Exception e) {
            return null;
        }
    }

    private static String safe(String s) {
        return s == null ? "" : s;
    }

    private static String round1(Double d) {
        if (d == null) {
            return "";
        }
        double v = d.doubleValue();
        long r = Math.round(v * 10.0);
        return String.valueOf(r / 10.0);
    }

    private static String round4(Double d) {
        if (d == null) {
            return "";
        }
        double v = d.doubleValue();
        long r = Math.round(v * 10000.0);
        return String.valueOf(r / 10000.0);
    }

    private static String capitalize(String s) {
        if (s == null) {
            return null;
        }
        String t = s.trim();
        if (t.length() == 0) {
            return t;
        }
        return t.substring(0, 1).toUpperCase() + t.substring(1);
    }

    private static LatLon parseLatLon(String s) {
        if (s == null) {
            return null;
        }
        String t = s.trim();
        int comma = t.indexOf(',');
        if (comma <= 0 || comma >= t.length() - 1) {
            return null;
        }
        String a = t.substring(0, comma).trim();
        String b = t.substring(comma + 1).trim();
        if (a.length() == 0 || b.length() == 0) {
            return null;
        }
        try {
            double lat = Double.parseDouble(a);
            double lon = Double.parseDouble(b);
            if (lat < -90.0 || lat > 90.0 || lon < -180.0 || lon > 180.0) {
                return null;
            }
            LatLon ll = new LatLon();
            ll.lat = a;
            ll.lon = b;
            return ll;
        } catch (Exception e) {
            return null;
        }
    }

    private static class LatLon {
        String lat;
        String lon;
    }

    private static class WeatherResult {
        String city;
        String country;
        String weatherMain;
        String weatherDesc;
        Double temp;
        Double feelsLike;
        Long humidity;
        Long pressure;
        Double windSpeed;
        Double lat;
        Double lon;
    }
}
