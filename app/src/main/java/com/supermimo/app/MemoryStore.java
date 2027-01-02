package com.supermimo.app;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * Memoria local do Super MiMo.
 *
 * Guarda: chave da API, perfil, preferencias, memorias, voz e o historico
 * da conversa de cada espaco.
 *
 * VERSAO BLINDADA — protecoes contra perda de dados:
 *  1. Nunca troca uma conversa com conteudo por uma conversa vazia.
 *  2. Cada conversa guarda uma copia de reserva automatica.
 *  3. Se a leitura da conversa falhar, restaura a reserva sozinho.
 *  4. Nunca grava um campo vazio por cima de um campo que ja tem conteudo.
 *  5. Gravacoes importantes usam commit(), que grava na hora.
 *  6. A migracao antiga nao apaga mais o historico original.
 */
public class MemoryStore {

    private static final String PREFS = "super_mimo";
    private static final String SUFIXO_RESERVA = "_bak";

    /** A migragem roda uma unica vez por execucao do app. */
    private static boolean migracaoJaVerificada = false;

    private final SharedPreferences prefs;
    private final SpaceStore spaceStore;

    public MemoryStore(Context context) {
        Context app = context.getApplicationContext();
        prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        spaceStore = SpaceStore.get(app);

        if (!migracaoJaVerificada) {
            migracaoJaVerificada = true;
            migrarConversaAntiga();
        }

        BackupHelper.backupDaSessao(app);
        BackupExportHelper.aoAbrir(app);
    }

    // ==================== CHAVE DA API ====================

    public void setApiKey(String key) {
        String novo = key == null ? "" : key.trim();
        String atual = prefs.getString("api_key", "");

        if (novo.isEmpty() && atual != null && !atual.isEmpty()) {
            return;
        }
        if (atual != null && !atual.isEmpty() && !atual.equals(novo)) {
            prefs.edit().putString("api_key" + SUFIXO_RESERVA, atual).commit();
        }
        prefs.edit().putString("api_key", novo).commit();
    }

    public String getApiKey() {
        String v = prefs.getString("api_key", "");
        if (v == null || v.isEmpty()) {
            String b = prefs.getString("api_key" + SUFIXO_RESERVA, "");
            if (b != null && !b.isEmpty()) {
                prefs.edit().putString("api_key", b).commit();
                return b;
            }
            return "";
        }
        return v;
    }

    public boolean hasApiKey() {
        return !getApiKey().isEmpty();
    }

    // ==================== VOZ E SOM ====================

    public void setSoundOn(boolean on) {
        prefs.edit().putBoolean("sound_on", on).commit();
    }

    public boolean isSoundOn() {
        return prefs.getBoolean("sound_on", true);
    }

    public void setVoiceMode(String mode) {
        prefs.edit().putString("voice_mode", mode == null ? "google" : mode).commit();
    }

    public String getVoiceMode() {
        return prefs.getString("voice_mode", "google");
    }

    public void setVoiceId(String voiceId) {
        prefs.edit().putString("voice_id", voiceId == null ? "" : voiceId).commit();
    }

    public String getVoiceId() {
        return prefs.getString("voice_id", "");
    }

    public void setGoogleMaleVoice(boolean male) {
        prefs.edit().putBoolean("google_male_voice", male).commit();
    }

    public boolean isGoogleMaleVoice() {
        return prefs.getBoolean("google_male_voice", true);
    }

    public void setGoogleCloudKey(String key) {
        String novo = key == null ? "" : key.trim();
        String atual = prefs.getString("gcloud_key", "");

        if (novo.isEmpty() && atual != null && !atual.isEmpty()) {
            return;
        }
        if (atual != null && !atual.isEmpty() && !atual.equals(novo)) {
            prefs.edit().putString("gcloud_key" + SUFIXO_RESERVA, atual).commit();
        }
        prefs.edit().putString("gcloud_key", novo).commit();
    }

    public String getGoogleCloudKey() {
        String v = prefs.getString("gcloud_key", "");
        if (v == null || v.isEmpty()) {
            String b = prefs.getString("gcloud_key" + SUFIXO_RESERVA, "");
            if (b != null && !b.isEmpty()) {
                prefs.edit().putString("gcloud_key", b).commit();
                return b;
            }
            return "";
        }
        return v;
    }

    public boolean hasGoogleCloudKey() {
        return !getGoogleCloudKey().isEmpty();
    }

    public void setGoogleCloudVoice(String voiceName) {
        prefs.edit().putString("gcloud_voice", voiceName == null ? "" : voiceName.trim()).commit();
    }

    public String getGoogleCloudVoice() {
        String v = prefs.getString("gcloud_voice", "");
        return (v == null || v.isEmpty()) ? "pt-BR-Neural2-B" : v;
    }

    // ==================== PERFIL E MEMORIAS (BLINDADOS) ====================

    /**
     * Grava o perfil. Por seguranca, um texto vazio NAO apaga um perfil
     * que ja existe. Para apagar de verdade, use limparPerfil().
     */
    public void setProfile(String profile) {
        setProfile(profile, false);
    }

    public void setProfile(String profile, boolean permitirApagar) {
        String novo = profile == null ? "" : profile.trim();
        String atual = prefs.getString("profile", "");

        if (novo.isEmpty() && !permitirApagar && atual != null && !atual.isEmpty()) {
            return;
        }
        if (atual != null && !atual.isEmpty() && !atual.equals(novo)) {
            prefs.edit().putString("profile" + SUFIXO_RESERVA, atual).commit();
        }
        prefs.edit().putString("profile", novo).commit();
    }

    public String getProfile() {
        String v = prefs.getString("profile", "");
        if (v == null || v.isEmpty()) {
            String b = prefs.getString("profile" + SUFIXO_RESERVA, "");
            if (b != null && !b.isEmpty()) {
                prefs.edit().putString("profile", b).commit();
                return b;
            }
            return "";
        }
        return v;
    }

    /** Apaga o perfil de verdade, a pedido do usuario. */
    public void limparPerfil() {
        prefs.edit().putString("profile", "").commit();
    }

    /**
     * Grava as memorias. Por seguranca, um texto vazio NAO apaga memorias
     * que ja existem. Para apagar de verdade, use limparMemorias().
     */
    public void setMemory(String memory) {
        setMemory(memory, false);
    }

    public void setMemory(String memory, boolean permitirApagar) {
        String novo = memory == null ? "" : memory.trim();
        String atual = prefs.getString("memory", "");

        if (novo.isEmpty() && !permitirApagar && atual != null && !atual.isEmpty()) {
            return;
        }
        if (atual != null && !atual.isEmpty() && !atual.equals(novo)) {
            prefs.edit().putString("memory" + SUFIXO_RESERVA, atual).commit();
        }
        prefs.edit().putString("memory", novo).commit();
    }

    public String getMemory() {
        String v = prefs.getString("memory", "");
        if (v == null || v.isEmpty()) {
            String b = prefs.getString("memory" + SUFIXO_RESERVA, "");
            if (b != null && !b.isEmpty()) {
                prefs.edit().putString("memory", b).commit();
                return b;
            }
            return "";
        }
        return v;
    }

    /** Apaga as memorias de verdade, a pedido do usuario. */
    public void limparMemorias() {
        prefs.edit().putString("memory", "").commit();
    }

    // ==================== DADOS DO PAINEL ====================

    public void setPlace(String place) {
        prefs.edit().putString("place", place == null ? "" : place.trim()).commit();
    }

    public String getPlace() {
        return prefs.getString("place", "");
    }

    public void setWeather(String temp, String desc) {
        prefs.edit()
                .putString("weather_temp", temp == null ? "" : temp.trim())
                .putString("weather_desc", desc == null ? "" : desc.trim())
                .commit();
    }

    public String getWeather() {
        return prefs.getString("weather_temp", "");
    }

    public String getWeatherDesc() {
        return prefs.getString("weather_desc", "");
    }

    public void setLastCoords(double lat, double lon) {
        prefs.edit().putLong("last_lat", Double.doubleToRawLongBits(lat))
                .putLong("last_lon", Double.doubleToRawLongBits(lon)).commit();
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
                .commit();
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

    // ==================== CONVERSA POR ESPACO (BLINDADA) ====================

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

    /** Conversa de um espaco especifico. Se a leitura falhar, usa a reserva. */
    public List<ChatMessage> loadChat(String spaceId) {
        String chave = chaveDaConversa(spaceId);

        List<ChatMessage> messages = lerConversa(chave);
        if (!messages.isEmpty()) {
            return messages;
        }

        // A leitura principal veio vazia: tenta a copia de reserva.
        List<ChatMessage> reserva = lerConversa(chave + SUFIXO_RESERVA);
        if (!reserva.isEmpty()) {
            String json = paraJson(reserva);
            if (json != null) {
                prefs.edit().putString(chave, json).commit();
            }
            return reserva;
        }

        return messages;
    }

    /** Le uma conversa de uma chave, sem lanzar erro. */
    private List<ChatMessage> lerConversa(String chave) {
        List<ChatMessage> messages = new ArrayList<>();
        try {
            String json = prefs.getString(chave, "");
            if (json == null || json.isEmpty()) {
                return messages;
            }
            JSONArray arr = new JSONArray(json);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) {
                    continue;
                }
                messages.add(new ChatMessage(
                        o.optString("role", "assistant"),
                        o.optString("text", ""),
                        o.optLong("timestamp", 0L)));
            }
        } catch (Exception ignored) {
        }
        return messages;
    }

    /** Converte a lista de mensagens em texto JSON. */
    private String paraJson(List<ChatMessage> messages) {
        try {
            JSONArray arr = new JSONArray();
            if (messages != null) {
                for (ChatMessage m : messages) {
                    if (m == null) {
                        continue;
                    }
                    JSONObject o = new JSONObject();
                    o.put("role", m.role == null ? "assistant" : m.role);
                    o.put("text", m.text == null ? "" : m.text);
                    o.put("timestamp", m.timestamp);
                    arr.put(o);
                }
            }
            return arr.toString();
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * Guarda a conversa de um espaco.
     * BLINDAGEM: recusa gravar uma conversa vazia por cima de uma que tem conteudo.
     */
    public void saveChat(String spaceId, List<ChatMessage> messages) {
        try {
            String chave = chaveDaConversa(spaceId);
            String atual = prefs.getString(chave, "");
            boolean atualTemConteudo = atual != null && !atual.isEmpty() && !atual.equals("[]");
            boolean novoVazio = (messages == null || messages.isEmpty());

            if (novoVazio && atualTemConteudo) {
                // Protecao: nao apaga a conversa existente.
                return;
            }

            String novoJson = paraJson(messages);
            if (novoJson == null) {
                return;
            }

            // Guarda a versao anterior como reserva antes de trocar.
            if (atualTemConteudo && !atual.equals(novoJson)) {
                prefs.edit().putString(chave + SUFIXO_RESERVA, atual).commit();
            }

            prefs.edit().putString(chave, novoJson).commit();
        } catch (Exception ignored) {
        }
    }

    /** Quantas mensagens um espaco tem. */
    public int contarMensagens(String spaceId) {
        String chave = chaveDaConversa(spaceId);
        try {
            String json = prefs.getString(chave, "");
            if (json == null || json.isEmpty() || json.equals("[]")) {
                json = prefs.getString(chave + SUFIXO_RESERVA, "");
            }
            if (json == null || json.isEmpty()) {
                return 0;
            }
            return new JSONArray(json).length();
        } catch (Exception e) {
            return 0;
        }
    }

    /**
     * Apaga a conversa de um espaco.
     * Apaga tambem a reserva, senao ela voltaria sozinha.
     */
    public void limparConversa(String spaceId) {
        String chave = chaveDaConversa(spaceId);
        prefs.edit().remove(chave).remove(chave + SUFIXO_RESERVA).commit();
    }

    /** Apaga a conversa do espaco aberto agora. */
    public void limparConversaAtiva() {
        limparConversa(spaceStore.idAtivo());
    }

    /** Apaga a conversa de um espaco. */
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
     *
     * VERSAO BLINDADA: o historico antigo NAO e mais apagado. Ele fica
     * guardado como reserva, para o caso de algo dar errado.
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
                boolean hubVazio = (jaExiste == null || jaExiste.isEmpty() || jaExiste.equals("[]"));

                if (hubVazio) {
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

                    prefs.edit().putString(chaveHub, saida.toString()).commit();
                }

                // BLINDAGEM: guarda o original em vez de apagar.
                prefs.edit().putString("chat_history" + SUFIXO_RESERVA, antiga).commit();
            }

            spaceStore.marcarConversaAntigaMigrada();

        } catch (Exception ignored) {
        }
    }

    // ==================== HISTORICO E BUSCA ====================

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

    // ==================== DIAGNOSTICO ====================

    /** Resumo do que esta guardado, para mostrar na tela de Ajustes. */
    public String diagnostico() {
        try {
            int totalEspacos = spaceStore.listar().size();
            int totalMsgs = 0;
            for (Space s : spaceStore.listar()) {
                totalMsgs += contarMensagens(s.id);
            }
            return totalEspacos + (totalEspacos == 1 ? " espaço" : " espaços")
                    + " • " + totalMsgs + (totalMsgs == 1 ? " mensagem" : " mensagens");
        } catch (Exception e) {
            return "não consegui ler agora";
        }
    }
}
