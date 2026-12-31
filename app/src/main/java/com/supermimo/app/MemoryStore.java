package com.supermimo.app;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * Guarda tudo no celular, de forma privada:
 * - chave da API
 * - perfil do usuario
 * - memorias de longo prazo
 * - historico da conversa
 * - preferencia de som, tipo de voz e voz masculina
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

    public static class ChatMessage {
        public String role;   // "user" ou "assistant"
        public String text;

        public ChatMessage(String role, String text) {
            this.role = role;
            this.text = text;
        }
    }

    private final SharedPreferences prefs;

    public MemoryStore(Context context) {
        prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    // ---------- Chave da API ----------
    public void setApiKey(String key) {
        prefs.edit().putString(KEY_API, key.trim()).apply();
    }

    public String getApiKey() {
        return prefs.getString(KEY_API, "");
    }

    public boolean hasApiKey() {
        return !getApiKey().isEmpty();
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

    // ---------- Tipo de voz: "mimo" (oficial, nuvem) ou "google" (local) ----------
    public void setVoiceMode(String mode) {
        prefs.edit().putString(KEY_VOICE, mode).apply();
    }

    public String getVoiceMode() {
        return prefs.getString(KEY_VOICE, "mimo");
    }

    // ---------- Voz do MiMo: "Milo" (masculina) ou "Dean" (masculina grave) ----------
    public void setVoiceId(String id) {
        prefs.edit().putString(KEY_VOICE_ID, id).apply();
    }

    public String getVoiceId() {
        return prefs.getString(KEY_VOICE_ID, "Milo");
    }

    // ---------- Preferir voz masculina do Google ----------
    public void setGoogleMaleVoice(boolean male) {
        prefs.edit().putBoolean(KEY_GOOGLE_MALE, male).apply();
    }

    public boolean isGoogleMaleVoice() {
        return prefs.getBoolean(KEY_GOOGLE_MALE, true);
    }

    // ---------- Historico da conversa ----------
    public void saveChat(List<ChatMessage> messages) {
        try {
            JSONArray arr = new JSONArray();
            for (ChatMessage m : messages) {
                JSONObject o = new JSONObject();
                o.put("role", m.role);
                o.put("text", m.text);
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
                messages.add(new ChatMessage(o.getString("role"), o.getString("text")));
            }
        } catch (Exception ignored) {
        }
        return messages;
    }
}
