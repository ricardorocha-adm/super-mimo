package com.supermimo.app;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * Guarda tudo no celular: chave da API, perfil, preferencias e conversas.
 * Nada sai do dispositivo.
 */
public class MemoryStore {

    private static final String PREFS = "super_mimo_prefs";
    private static final String KEY_API = "api_key";
    private static final String KEY_PROFILE = "profile";
    private static final String KEY_MEMORY = "memory";
    private static final String KEY_CHAT = "chat_history";
    private static final String KEY_SOUND = "sound_on";

    private final SharedPreferences prefs;

    public MemoryStore(Context context) {
        prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    // ---------- Chave da API ----------
    public void setApiKey(String key) {
        prefs.edit().putString(KEY_API, key == null ? "" : key.trim()).apply();
    }

    public String getApiKey() {
        return prefs.getString(KEY_API, "");
    }

    public boolean hasApiKey() {
        return !getApiKey().isEmpty();
    }

    // ---------- Perfil e preferencias ----------
    public void setProfile(String profile) {
        prefs.edit().putString(KEY_PROFILE, profile == null ? "" : profile.trim()).apply();
    }

    public String getProfile() {
        return prefs.getString(KEY_PROFILE, "");
    }

    public void setMemory(String memory) {
        prefs.edit().putString(KEY_MEMORY, memory == null ? "" : memory.trim()).apply();
    }

    public String getMemory() {
        return prefs.getString(KEY_MEMORY, "");
    }

    // ---------- Som (voz ligada/desligada) ----------
    public void setSoundOn(boolean on) {
        prefs.edit().putBoolean(KEY_SOUND, on).apply();
    }

    public boolean isSoundOn() {
        return prefs.getBoolean(KEY_SOUND, true);
    }

    // ---------- Historico da conversa ----------
    public static class ChatMessage {
        public final String role;   // "user" ou "assistant"
        public final String text;

        public ChatMessage(String role, String text) {
            this.role = role;
            this.text = text;
        }
    }

    public void saveChat(List<ChatMessage> messages) {
        JSONArray array = new JSONArray();
        for (ChatMessage m : messages) {
            try {
                JSONObject obj = new JSONObject();
                obj.put("role", m.role);
                obj.put("text", m.text);
                array.put(obj);
            } catch (JSONException ignored) {
            }
        }
        prefs.edit().putString(KEY_CHAT, array.toString()).apply();
    }

    public List<ChatMessage> loadChat() {
        List<ChatMessage> messages = new ArrayList<>();
        String json = prefs.getString(KEY_CHAT, "");
        if (json.isEmpty()) {
            return messages;
        }
        try {
            JSONArray array = new JSONArray(json);
            for (int i = 0; i < array.length(); i++) {
                JSONObject obj = array.getJSONObject(i);
                messages.add(new ChatMessage(
                        obj.optString("role", "user"),
                        obj.optString("text", "")));
            }
        } catch (JSONException ignored) {
        }
        return messages;
    }

    public void clearChat() {
        prefs.edit().remove(KEY_CHAT).apply();
    }
}
