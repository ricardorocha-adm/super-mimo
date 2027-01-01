package com.supermimo.app;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * Memoria local do Super MiMo.
 * Guarda: chave da API, perfil, preferencias, memorias, voz e o historico
 * da conversa de cada espaco.
 *
 * A partir da versao 5.0, cada espaco tem a propria conversa. A conversa
 * antiga do app e movida sozinha para o MiMo Hub na primeira abertura.
 *
 * Cada mensagem guarda o papel (user ou assistant), o texto e o horario.
 */
public class MemoryStore {

    private static final String PREFS = "super_mimo";

    private final SharedPreferences prefs;
    private final SpaceStore spaceStore;

    public MemoryStore(Context context) {
        Context app = context.getApplicationContext();
        prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        spaceStore = SpaceStore.get(app);
        migrarConversaAntiga();
    }

    // ==================== CHAVE DA API ====================

    public void setApiKey(String key) {
        prefs.edit().putString("api_key", key == null ? "" : key.trim()).apply();
    }

    public String getApiKey() {
        return prefs.getString("api_key", "");
    }

    public boolean hasApiKey() {
        return !getApiKey().isEmpty();
    }

    // ==================== VOZ E SOM ====================

    public void setSoundOn(boolean on) {
        prefs.edit().putBoolean("sound_on", on).apply();
    }

    public boolean isSoundOn() {
        return prefs.getBoolean("sound_on", true);
    }

    public void setVoiceMode(String mode) {
        prefs.edit().putString("voice_mode", mode == null ? "google" : mode).apply();
    }

    public String getVoiceMode() {
        return prefs.getString("voice_mode", "google");
    }

    public void setVoiceId(String voiceId) {
        prefs.edit().putString("voice_id", voiceId == null ? "" : voiceId).apply();
    }

    public String getVoiceId() {
        return prefs.getString("voice_id", "");
    }

    public void setGoogleMaleVoice(boolean male) {
        prefs.edit().putBoolean("google_male_voice", male).apply();
    }

    public boolean isGoogleMaleVoice() {
        return prefs.getBoolean("google_male_voice", true);
    }

    public void setGoogleCloudKey(String key) {
        prefs.edit().putString("gcloud_key", key == null ? "" : key.trim()).apply();
    }

    public String getGoogleCloudKey() {
        return prefs.getString("gcloud_key", "");
    }

    public boolean hasGoogleCloudKey() {
        return !getGoogleCloudKey().isEmpty();
    }

    public void setGoogleCloudVoice(String voiceName) {
        prefs.edit().putString("gcloud_voice", voiceName == null ? "" : voiceName.trim()).apply();
    }

    public String getGoogleCloudVoice() {
        String v = prefs.getString("gcloud_voice", "");
        return (v == null || v.isEmpty()) ? "pt-BR-Neural2-B" : v;
    }

    // ==================== PERFIL, MEMORIA E DADOS DO PAINEL ====================

    public void setProfile(String profile) {
        prefs.edit().putString("profile", profile == null ? "" : profile.trim()).apply();
    }

    public String getProfile() {
        return prefs.getString("profile", "");
    }

    public void setMemory(String memory) {
        prefs.edit().putString("memory", memory == null ? "" : memory.trim()).apply();
    }

    public String getMemory() {
        return prefs.getString("memory", "");
    }

    public void setPlace(String place) {
        prefs.edit().putString("place", place == null ? "" : place.trim()).apply();
    }

    public String getPlace() {
        return prefs.getString("place", "");
    }

    public void setWeather(String temp, String desc) {
        prefs.edit()
                .putString("weather_temp", temp == null ? "" : temp.trim())
                .putString("weather_desc", desc == null ? "" : desc.trim())
                .apply();
    }

    public String getWeather() {
        return prefs.getString("weather_temp", "");
    }

    public String getWeatherDesc() {
        return prefs.getString("weather_desc", "");
    }

    public void setLastCoords(double lat, double lon) {
        prefs.edit().putLong("last_lat", Double.doubleToRawLongBits(lat))
                .putLong("last_lon", Double.doubleToRawLongBits(lon)).apply();
    }

    public double getLastLat() {
        return Double.longBitsToDouble(prefs.getLong("last_lat", 0L));
    }

    public double getLastLon() {
        return Double.longBitsToDouble(prefs.getLong("last_lon", 0L));
    }

    public void setNextEvent(String title, String when, String place, String summary) {
        prefs.edit()
                .putString("next_event_title", title == null ? "" : title)
                .putString("next_event_when", when == null ? "" : when)
                .putString("next_event_place", place == null ? "" : place)
                .putString("next_event_summary", summary == null ? "" : summary)
                .apply();
    }

    public String getNextEventTitle() {
        return prefs.getString("next_event_title", "");
    }

    public String getNextEventWhen() {
        return prefs.getString("next_event_when", "");
    }

    public String getNextEventPlace() {
        return prefs.getString("next_event_place", "");
    }

    public String getNextEventSummary() {
        return prefs.getString("next_event_summary", "");
    }

    // ==================== CONVERSA POR ESPACO ====================

    /**
     * Uma mensagem da conversa.
     * role: "user" ou "assistant".
     * text: o conteudo da mensagem.
     * timestamp: instante em que a mensagem foi criada.
     */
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

    /** Chave onde a conversa de um espaco fica guardada. */
    private String chaveDaConversa(String spaceId) {
        String id = (spaceId == null || spaceId.isEmpty()) ? Space.ID_HUB : spaceId;
        return "chat_" + id;
    }

    /** Conversa do espaco aberto agora. */
    public List<ChatMessage> loadChat() {
        return loadChat(spaceStore.idAtivo());
    }

    /** Guarda a conversa do espaco aberto agora. */
    public void saveChat(List<ChatMessage> messages) {
        saveChat(spaceStore.idAtivo(), messages);
    }

    /** Conversa de um espaco especifico. */
    public List<ChatMessage> loadChat(String spaceId) {
        List<ChatMessage> messages = new ArrayList<>();
        try {
            String json = prefs.getString(chaveDaConversa(spaceId), "");
            if (json == null || json.isEmpty()) {
                return messages;
            }
            JSONArray arr = new JSONArray(json);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                messages.add(new ChatMessage(
                        o.optString("role", "assistant"),
                        o.optString("text", ""),
                        o.optLong("timestamp", 0L)));
            }
        } catch (Exception ignored) {
        }
        return messages;
    }

    /** Guarda a conversa de um espaco especifico. */
    public void saveChat(String spaceId, List<ChatMessage> messages) {
        try {
            JSONArray arr = new JSONArray();
            if (messages != null) {
                for (ChatMessage m : messages) {
                    JSONObject o = new JSONObject();
                    o.put("role", m.role);
                    o.put("text", m.text);
                    o.put("timestamp", m.timestamp);
                    arr.put(o);
                }
            }
            prefs.edit().putString(chaveDaConversa(spaceId), arr.toString()).apply();
        } catch (Exception ignored) {
        }
    }

    /** Quantas mensagens um espaco tem. */
    public int contarMensagens(String spaceId) {
        try {
            String json = prefs.getString(chaveDaConversa(spaceId), "");
            if (json == null || json.isEmpty()) {
                return 0;
            }
            return new JSONArray(json).length();
        } catch (Exception e) {
            return 0;
        }
    }

    /** Apaga a conversa de um espaco. */
    public void limparConversa(String spaceId) {
        prefs.edit().remove(chaveDaConversa(spaceId)).apply();
    }

    /** Apaga a conversa do espaco aberto agora. */
    public void limparConversaAtiva() {
        limparConversa(spaceStore.idAtivo());
    }

    /** Apaga a conversa de um espaco e o registro dele. */
    public void apagarConversaDoEspaco(String spaceId) {
        limparConversa(spaceId);
    }

    /** A conversa de um espaco ja teve alguma mensagem do usuario? */
    public boolean espacoTemConversa(String spaceId) {
        try {
            List<ChatMessage> msgs = loadChat(spaceId);
            for (ChatMessage m : msgs) {
                if (m != null && "user".equals(m.role)) {
                    return true;
                }
            }
        } catch (Exception ignored) {
        }
        return false;
    }

    // ==================== MIGRACAO DA CONVERSA ANTIGA ====================

    /**
     * Move a conversa que existia antes dos espacos para dentro do MiMo Hub.
     * Acontece uma unica vez, sozinha. Nada se perde. As mensagens antigas
     * que nao tinham horario recebem o horario atual.
     */
    private void migrarConversaAntiga() {
        try {
            if (spaceStore.conversaAntigaMigrada()) {
                return;
            }

            String antiga = prefs.getString("chat_history", "");

            if (antiga != null && !antiga.isEmpty()) {
                String chaveHub = chaveDaConversa(Space.ID_HUB);
                String jaExiste = prefs.getString(chaveHub, "");

                if (jaExiste == null || jaExiste.isEmpty()) {
                    JSONArray entrada = new JSONArray(antiga);
                    JSONArray saida = new JSONArray();
                    long agora = System.currentTimeMillis();

                    for (int i = 0; i < entrada.length(); i++) {
                        JSONObject o = entrada.optJSONObject(i);
                        if (o == null) {
                            continue;
                        }
                        JSONObject novo = new JSONObject();
                        novo.put("role", o.optString("role", "assistant"));
                        novo.put("text", o.optString("text", ""));
                        novo.put("timestamp", o.optLong("timestamp", agora));
                        saida.put(novo);
                    }

                    prefs.edit().putString(chaveHub, saida.toString()).apply();
                }

                prefs.edit().remove("chat_history").apply();
            }

            spaceStore.marcarConversaAntigaMigrada();

        } catch (Exception ignored) {
        }
    }

    // ==================== HISTORICO E BUSCA (TODOS OS ESPACOS) ====================

    /**
     * Um trecho de conversa encontrado em algum espaco.
     * Usado pela tela de busca.
     */
    public static class TrechoConversa {
        public String spaceId = Space.ID_HUB;
        public String spaceNome = "MiMo Hub";
        public String spaceIcone = "\uD83D\uDCE5";
        public String role = "assistant";
        public String text = "";
        public long timestamp = 0L;
        public int indice = 0;

        public TrechoConversa() {
        }
    }

    /** Procura um texto na conversa de todos os espacos. */
    public List<TrechoConversa> buscarEmTodosOsEspacos(String termo) {
        List<TrechoConversa> encontrados = new ArrayList<>();

        if (termo == null || termo.trim().isEmpty()) {
            return encontrados;
        }

        String alvo = termo.trim().toLowerCase();

        try {
            for (Space s : spaceStore.listar()) {
                List<ChatMessage> msgs = loadChat(s.id);
                for (int i = 0; i < msgs.size(); i++) {
                    ChatMessage m = msgs.get(i);
                    if (m == null || m.text == null) {
                        continue;
                    }
                    if (m.text.toLowerCase().contains(alvo)) {
                        TrechoConversa t = new TrechoConversa();
                        t.spaceId = s.id;
                        t.spaceNome = s.nome;
                        t.spaceIcone = s.icone;
                        t.role = m.role;
                        t.text = m.text;
                        t.timestamp = m.timestamp;
                        t.indice = i;
                        encontrados.add(t);
                    }
                }
            }
        } catch (Exception ignored) {
        }

        return encontrados;
    }

    /** Apaga a conversa de todos os espacos. Usado no botao "Limpar tudo". */
    public void limparTodasAsConversas() {
        try {
            for (Space s : spaceStore.listar()) {
                limparConversa(s.id);
            }
        } catch (Exception ignored) {
        }
    }
}
