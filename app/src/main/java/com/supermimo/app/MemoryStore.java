package com.supermimo.app;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * Guarda tudo no celular, de forma privada:
 * - chaves da API
 * - perfil e memorias do usuario
 * - historico da conversa
 * - preferencias de som e voz
 * - ultima localizacao, clima e compromisso conhecidos
 */
public class MemoryStore {

    private static final String PREFS = "super_mimo_prefs";
    private static final String KEY_API = "api_key";
    private static final String KEY_PROFILE = "user_profile";
    private static final String KEY_MEMORY = "long_term_memory";
    private static final String KEY_CHAT = "chat_history";
    private static final String KEY_SOUND = "sound_on";
    private static final String KEY_VOICE = "voice_mode";
    private static final String KEY_VOICE_ID = "voice_id";
    private static final String KEY_GOOGLE_MALE = "google_male_voice";
    private static final String KEY_GCLOUD_KEY = "gcloud_key";
    private static final String KEY_GCLOUD_VOICE = "gcloud_voice";
    private static final String KEY_PLACE = "last_place";
    private static final String KEY_WEATHER = "last_weather";
    private static final String KEY_WEATHER_DESC = "last_weather_desc";
    private static final String KEY_LAT = "last_lat";
    private static final String KEY_LON = "last_lon";
    private static final String KEY_EVENTO_TITULO = "next_event_title";
    private static final String KEY_EVENTO_QUANDO = "next_event_when";
    private static final String KEY_EVENTO_LOCAL = "next_event_place";
    private static final String KEY_EVENTO_RESUMO = "next_event_summary";

    public static class ChatMessage {
        public String role;
        public String text;
        public long timestamp;

        public ChatMessage(String role, String text) {
            this.role = role;
            this.text = text;
            this.timestamp = System.currentTimeMillis();
        }

        public ChatMessage(String role, String text, long timestamp) {
            this.role = role;
            this.text = text;
            this.timestamp = timestamp;
        }
    }

    private final SharedPreferences prefs;

    public MemoryStore(Context context) {
        prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    // ---------- Chave da API MiMo ----------
    public void setApiKey(String key) {
        prefs.edit().putString(KEY_API, key.trim()).apply();
    }

    public String getApiKey() {
        return prefs.getString(KEY_API, "");
    }

    public boolean hasApiKey() {
        return !getApiKey().isEmpty();
    }

    // ---------- Chave da voz Google Cloud ----------
    public void setGoogleCloudKey(String key) {
        prefs.edit().putString(KEY_GCLOUD_KEY, key.trim()).apply();
    }

    public String getGoogleCloudKey() {
        return prefs.getString(KEY_GCLOUD_KEY, "");
    }

    public boolean hasGoogleCloudKey() {
        return !getGoogleCloudKey().isEmpty();
    }

    // ---------- Voz masculina do Google Cloud ----------
    public void setGoogleCloudVoice(String voice) {
        prefs.edit().putString(KEY_GCLOUD_VOICE, voice).apply();
    }

    public String getGoogleCloudVoice() {
        return prefs.getString(KEY_GCLOUD_VOICE, "pt-BR-Neural2-B");
    }

    // ---------- Perfil do usuario ----------
    public void setProfile(String profile) {
        prefs.edit().putString(KEY_PROFILE, profile.trim()).apply();
    }

    public String getProfile() {
        return prefs.getString(KEY_PROFILE, "");
    }

    // ---------- Memorias de longo prazo ----------
    public void setMemory(String memory) {
        prefs.edit().putString(KEY_MEMORY, memory.trim()).apply();
    }

    public String getMemory() {
        return prefs.getString(KEY_MEMORY, "");
    }

    // ---------- Som ligado/desligado ----------
    public void setSoundOn(boolean on) {
        prefs.edit().putBoolean(KEY_SOUND, on).apply();
    }

    public boolean isSoundOn() {
        return prefs.getBoolean(KEY_SOUND, true);
    }

    // ---------- Tipo de voz ----------
    public void setVoiceMode(String mode) {
        prefs.edit().putString(KEY_VOICE, mode).apply();
    }

    public String getVoiceMode() {
        return prefs.getString(KEY_VOICE, "gcloud");
    }

    // ---------- Voz do MiMo ----------
    public void setVoiceId(String id) {
        prefs.edit().putString(KEY_VOICE_ID, id).apply();
    }

    public String getVoiceId() {
        return prefs.getString(KEY_VOICE_ID, "Milo");
    }

    // ---------- Voz masculina do Google local ----------
    public void setGoogleMaleVoice(boolean male) {
        prefs.edit().putBoolean(KEY_GOOGLE_MALE, male).apply();
    }

    public boolean isGoogleMaleVoice() {
        return prefs.getBoolean(KEY_GOOGLE_MALE, true);
    }

    // ---------- Ultima localizacao conhecida ----------
    public void setPlace(String place) {
        prefs.edit().putString(KEY_PLACE, place == null ? "" : place.trim()).apply();
    }

    public String getPlace() {
        return prefs.getString(KEY_PLACE, "");
    }

    public void setLastCoords(double lat, double lon) {
        prefs.edit().putString(KEY_LAT, String.valueOf(lat)).apply();
        prefs.edit().putString(KEY_LON, String.valueOf(lon)).apply();
    }

    public double getLastLat() {
        try {
            return Double.parseDouble(prefs.getString(KEY_LAT, "0"));
        } catch (Exception e) {
            return 0;
        }
    }

    public double getLastLon() {
        try {
            return Double.parseDouble(prefs.getString(KEY_LON, "0"));
        } catch (Exception e) {
            return 0;
        }
    }

    // ---------- Ultimo clima conhecido ----------
    public void setWeather(String temperatura, String descricao) {
        prefs.edit().putString(KEY_WEATHER, temperatura == null ? "" : temperatura.trim()).apply();
        prefs.edit().putString(KEY_WEATHER_DESC, descricao == null ? "" : descricao.trim()).apply();
    }

    public String getWeather() {
        return prefs.getString(KEY_WEATHER, "");
    }

    public String getWeatherDesc() {
        return prefs.getString(KEY_WEATHER_DESC, "");
    }

    // ---------- Proximo compromisso conhecido ----------
    public void setNextEvent(String titulo, String quando, String local, String resumo) {
        prefs.edit().putString(KEY_EVENTO_TITULO, titulo == null ? "" : titulo.trim()).apply();
        prefs.edit().putString(KEY_EVENTO_QUANDO, quando == null ? "" : quando.trim()).apply();
        prefs.edit().putString(KEY_EVENTO_LOCAL, local == null ? "" : local.trim()).apply();
        prefs.edit().putString(KEY_EVENTO_RESUMO, resumo == null ? "" : resumo.trim()).apply();
    }

    public String getNextEventTitle() {
        return prefs.getString(KEY_EVENTO_TITULO, "");
    }

    public String getNextEventWhen() {
        return prefs.getString(KEY_EVENTO_QUANDO, "");
    }

    public String getNextEventPlace() {
        return prefs.getString(KEY_EVENTO_LOCAL, "");
    }

    public String getNextEventSummary() {
        return prefs.getString(KEY_EVENTO_RESUMO, "");
    }

    // ---------- Historico da conversa ----------
    public void saveChat(List<ChatMessage> messages) {
        try {
            JSONArray arr = new JSONArray();
            for (ChatMessage m : messages) {
                JSONObject o = new JSONObject();
                o.put("role", m.role);
                o.put("text", m.text);
                o.put("timestamp", m.timestamp);
                arr.put(o);
            }
            prefs.edit().putString(KEY_CHAT, arr.toString()).apply();
        } catch (Exception ignored) {
        }
    }

    public List<ChatMessage> loadChat() {
        List<ChatMessage> messages = new ArrayList<>();
        try {
            String raw = prefs.getString(KEY_CHAT, "");
            if (raw.isEmpty()) {
                return messages;
            }
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                messages.add(new ChatMessage(
                        o.getString("role"),
                        o.getString("text"),
                        o.optLong("timestamp", 0)));
            }
        } catch (Exception ignored) {
        }
        return messages;
    }
}
